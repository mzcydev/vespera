package com.vespera.control.reply

import com.vespera.control.config.GpuProperties
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

data class GpuMessage(val role: String, val content: String)

@Component
class GpuClient(
	private val props: GpuProperties,
	private val mapper: ObjectMapper,
) {
	private val http: HttpClient = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.build()
	private val stubCounter = AtomicInteger(0)

	/**
	 * Calls the OpenAI-compatible chat completions endpoint with stream=true.
	 * Each token is passed to onDelta. Returns the full reply text.
	 */
	fun streamChat(
		messages: List<GpuMessage>,
		samplerOverrides: Map<String, Double>,
		onDelta: (String) -> Unit,
	): String {
		if (props.stub) return stubReply(onDelta)
		return callRemote(messages, samplerOverrides, onDelta)
	}

	/** Non-streaming style call used for background tasks such as memory summaries. */
	fun complete(
		messages: List<GpuMessage>,
		samplerOverrides: Map<String, Double>,
		stubResponse: String = "Stub summary of the story so far.",
	): String {
		if (props.stub) return stubResponse
		return callRemote(messages, samplerOverrides) { }
	}

	private fun callRemote(
		messages: List<GpuMessage>,
		samplerOverrides: Map<String, Double>,
		onDelta: (String) -> Unit,
	): String {
		val body = buildMap<String, Any> {
			put("model", props.model)
			put("stream", true)
			put("messages", messages.map { mapOf("role" to it.role, "content" to it.content) })
			put("temperature", samplerOverrides["temperature"] ?: 0.8)
			put("max_tokens", (samplerOverrides["max_tokens"] ?: 512.0).toInt())
			for (key in listOf("top_p", "min_p", "repetition_penalty")) {
				samplerOverrides[key]?.let { put(key, it) }
			}
		}
		val url = props.baseUrl.trimEnd('/') + "/chat/completions"
		val request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(props.requestTimeoutSeconds))
			.header("Content-Type", "application/json")
			.apply { if (props.apiKey.isNotBlank()) header("Authorization", "Bearer ${props.apiKey}") }
			.POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
			.build()

		val response = http.send(request, HttpResponse.BodyHandlers.ofLines())
		if (response.statusCode() !in 200..299) {
			val errorBody = response.body().use { it.limit(20).toList().joinToString("\n") }
			throw IllegalStateException("GPU endpoint returned HTTP ${response.statusCode()}: $errorBody")
		}

		val full = StringBuilder()
		response.body().use { lines ->
			lines.forEach { line ->
				if (!line.startsWith("data:")) return@forEach
				val payload = line.removePrefix("data:").trim()
				if (payload.isEmpty() || payload == "[DONE]") return@forEach
				val node = runCatching { mapper.readTree(payload) }.getOrNull() ?: return@forEach
				val delta = node.path("choices").path(0).path("delta").path("content").textValue()
				if (!delta.isNullOrEmpty()) {
					full.append(delta)
					onDelta(delta)
				}
			}
		}
		return full.toString()
	}

	/** Temporary stand-in until the real GPU worker is connected. See TODO.md. */
	private fun stubReply(onDelta: (String) -> Unit): String {
		val text = "This is stub reply ${stubCounter.incrementAndGet()} from Vespera. The GPU worker is not connected yet."
		val chunks = text.split(" ").mapIndexed { i, word -> if (i == 0) word else " $word" }
		val full = StringBuilder()
		for (chunk in chunks) {
			Thread.sleep(30)
			full.append(chunk)
			onDelta(chunk)
		}
		return full.toString()
	}
}
