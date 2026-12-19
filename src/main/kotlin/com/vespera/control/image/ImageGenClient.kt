package com.vespera.control.image

import com.vespera.control.config.ImageGenProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.concurrent.ThreadLocalRandom

/**
 * Image generation (beta).
 * Calls the Pollinations.ai text-to-image endpoint (no API key). Returns null on failure.
 */
@Component
class ImageGenClient(private val props: ImageGenProperties) {
	private val log = LoggerFactory.getLogger(javaClass)
	private val http: HttpClient = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.build()

	fun generate(prompt: String): Pair<String, ByteArray>? {
		val encoded = URLEncoder.encode(prompt, StandardCharsets.UTF_8).replace("+", "%20")
		val seed = ThreadLocalRandom.current().nextInt(1_000_000)
		val url = props.baseUrl.trimEnd('/') + "/" + encoded +
			"?width=${props.width}&height=${props.height}" +
			"&model=${URLEncoder.encode(props.model, StandardCharsets.UTF_8)}" +
			"&nologo=true&seed=$seed"
		return try {
			val request = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(props.timeoutSeconds))
				.header("Accept", "image/*")
				.GET()
				.build()
			val response = http.send(request, HttpResponse.BodyHandlers.ofByteArray())
			val contentType = response.headers().firstValue("Content-Type").orElse("")
				.substringBefore(';').trim().lowercase()
			val body = response.body()
			if (response.statusCode() !in 200..299 || !contentType.startsWith("image/") || body.isEmpty()) {
				log.warn("Image generation failed: HTTP {} content-type '{}'", response.statusCode(), contentType)
				null
			} else {
				contentType to body
			}
		} catch (e: Exception) {
			log.warn("Image generation request failed: {}", e.message)
			null
		}
	}
}
