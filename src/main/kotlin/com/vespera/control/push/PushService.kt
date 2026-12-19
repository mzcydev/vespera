package com.vespera.control.push

import com.vespera.control.model.DeviceToken
import com.vespera.control.repository.DeviceTokenRepository
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Instant
import java.util.Base64

/**
 * Sends check-in push notifications through Firebase Cloud Messaging (HTTP v1).
 * If no service account file is configured, it only logs that push is off.
 */
@Service
class PushService(
	private val devices: DeviceTokenRepository,
	private val mapper: ObjectMapper,
	@Value("\${vespera.push.fcm-service-account-file:}") private val serviceAccountFile: String,
) {
	private val log = LoggerFactory.getLogger(javaClass)
	private val http: HttpClient = HttpClient.newHttpClient()

	private data class CachedToken(val value: String, val expiresAt: Instant)

	@Volatile
	private var cachedToken: CachedToken? = null

	/** Sends one notification to every registered device. Failures are logged and never thrown. */
	fun send(title: String, body: String, chatId: String) {
		val tokens = devices.findAll()
		if (tokens.isEmpty()) return
		if (serviceAccountFile.isBlank()) {
			log.info("Push skipped: set FCM_SERVICE_ACCOUNT_FILE to enable notifications ({} device(s))", tokens.size)
			return
		}
		val account = runCatching { loadAccount() }.getOrElse {
			log.warn("Push skipped: cannot read service account file: {}", it.message)
			return
		}
		val accessToken = runCatching { accessToken(account) }.getOrElse {
			log.warn("Push skipped: cannot get FCM access token: {}", it.message)
			return
		}
		val projectId = account["project_id"] ?: run {
			log.warn("Push skipped: service account has no project_id")
			return
		}
		tokens.forEach { sendTo(it, projectId, accessToken, title, body, chatId) }
	}

	private fun loadAccount(): Map<String, String> {
		val parsed = mapper.readValue(File(serviceAccountFile).readText(), Map::class.java)
		return parsed.entries.associate { it.key.toString() to (it.value?.toString() ?: "") }
	}

	private fun accessToken(account: Map<String, String>): String {
		cachedToken?.let { if (it.expiresAt.isAfter(Instant.now().plusSeconds(60))) return it.value }
		val email = account["client_email"] ?: error("client_email missing")
		val privateKey = account["private_key"] ?: error("private_key missing")
		val tokenUri = account["token_uri"] ?: "https://oauth2.googleapis.com/token"
		val now = Instant.now().epochSecond
		val header = base64Url("""{"alg":"RS256","typ":"JWT"}""".toByteArray())
		val claims = base64Url(
			mapper.writeValueAsString(
				mapOf(
					"iss" to email,
					"scope" to "https://www.googleapis.com/auth/firebase.messaging",
					"aud" to tokenUri,
					"iat" to now,
					"exp" to now + 3600,
				)
			).toByteArray()
		)
		val unsigned = "$header.$claims"
		val der = Base64.getMimeDecoder().decode(
			privateKey.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "")
		)
		val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(der))
		val signer = Signature.getInstance("SHA256withRSA")
		signer.initSign(key)
		signer.update(unsigned.toByteArray())
		val assertion = "$unsigned.${base64Url(signer.sign())}"

		val form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", "UTF-8") +
			"&assertion=" + URLEncoder.encode(assertion, "UTF-8")
		val request = HttpRequest.newBuilder(URI.create(tokenUri))
			.header("Content-Type", "application/x-www-form-urlencoded")
			.POST(HttpRequest.BodyPublishers.ofString(form))
			.build()
		val response = http.send(request, HttpResponse.BodyHandlers.ofString())
		if (response.statusCode() !in 200..299) error("token endpoint returned ${response.statusCode()}")
		val json = mapper.readValue(response.body(), Map::class.java)
		val value = json["access_token"]?.toString() ?: error("no access_token in response")
		val expiresIn = json["expires_in"]?.toString()?.toLongOrNull() ?: 3600L
		cachedToken = CachedToken(value, Instant.now().plusSeconds(expiresIn))
		return value
	}

	private fun sendTo(device: DeviceToken, projectId: String, accessToken: String, title: String, body: String, chatId: String) {
		val payload = mapper.writeValueAsString(
			mapOf(
				"message" to mapOf(
					"token" to device.token,
					"notification" to mapOf("title" to title, "body" to body),
					"data" to mapOf("chatId" to chatId),
				)
			)
		)
		val request = HttpRequest.newBuilder(URI.create("https://fcm.googleapis.com/v1/projects/$projectId/messages:send"))
			.header("Authorization", "Bearer $accessToken")
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(payload))
			.build()
		runCatching {
			val response = http.send(request, HttpResponse.BodyHandlers.ofString())
			if (response.statusCode() in 200..299) {
				log.info("Push sent to device {}", device.id)
			} else {
				log.warn("Push failed for device {}: {} {}", device.id, response.statusCode(), response.body().take(200))
				if (response.statusCode() == 404 || response.body().contains("UNREGISTERED")) {
					device.id?.let { devices.deleteById(it) }
				}
			}
		}.onFailure { log.warn("Push failed for device {}: {}", device.id, it.message) }
	}

	private fun base64Url(bytes: ByteArray): String =
		Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
