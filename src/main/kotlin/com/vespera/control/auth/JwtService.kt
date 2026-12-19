package com.vespera.control.auth

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

const val AUTH_COOKIE = "vespera_token"

/** Small HS256 JWT issuer and verifier. No external library is needed. */
@Service
class JwtService(
	private val mapper: ObjectMapper,
	@Value("\${vespera.auth.jwt-secret:}") secret: String,
	@Value("\${vespera.auth.token-ttl-hours:720}") private val ttlHours: Long,
) {
	private val log = LoggerFactory.getLogger(javaClass)
	private val key: SecretKeySpec
	private val encoder = Base64.getUrlEncoder().withoutPadding()
	private val decoder = Base64.getUrlDecoder()

	init {
		val raw = if (secret.isBlank()) {
			val generated = ByteArray(32).also { SecureRandom().nextBytes(it) }
			log.warn("JWT_SECRET is not set. Generated a random key; tokens become invalid after a server restart.")
			generated
		} else {
			// Always use a 32-byte key, even if the configured secret is shorter.
			MessageDigest.getInstance("SHA-256").digest(secret.toByteArray())
		}
		key = SecretKeySpec(raw, "HmacSHA256")
	}

	data class Issued(val token: String, val expiresAt: Instant)
	data class Claims(val username: String, val sessionId: String?)

	fun issue(username: String, sessionId: String? = null): Issued {
		val now = Instant.now()
		val expiresAt = now.plusSeconds(ttlHours * 3600)
		val header = encoder.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
		val claims = mutableMapOf<String, Any>(
			"sub" to username,
			"iat" to now.epochSecond,
			"exp" to expiresAt.epochSecond,
		)
		if (sessionId != null) claims["sid"] = sessionId
		val payload = encoder.encodeToString(mapper.writeValueAsBytes(claims))
		val signature = sign("$header.$payload")
		return Issued("$header.$payload.$signature", expiresAt)
	}

	/** Returns the username and session id when the token is valid and not expired, else null. */
	fun verifyClaims(token: String): Claims? {
		val parts = token.split(".")
		if (parts.size != 3) return null
		val expected = sign("${parts[0]}.${parts[1]}")
		if (!MessageDigest.isEqual(expected.toByteArray(), parts[2].toByteArray())) return null
		return runCatching {
			val payload = mapper.readTree(decoder.decode(parts[1]))
			val exp = payload.path("exp").asLong(0)
			val sub = payload.path("sub").textValue()
			val sid = payload.path("sid").let { if (it.isString) it.textValue() else null }
			if (sub.isNullOrBlank() || exp <= Instant.now().epochSecond) null else Claims(sub, sid)
		}.getOrNull()
	}

	/** Returns the username when the token is valid and not expired, else null. */
	fun verify(token: String): String? = verifyClaims(token)?.username

	private fun sign(data: String): String {
		val mac = Mac.getInstance("HmacSHA256")
		mac.init(key)
		return encoder.encodeToString(mac.doFinal(data.toByteArray()))
	}
}
