package com.vespera.control.reply

import com.vespera.control.config.GpuProperties
import org.redisson.api.RedissonClient
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class GpuMessage(val role: String, val content: String)

@Component
class GpuClient(
	private val props: GpuProperties,
	private val mapper: ObjectMapper,
	private val redisson: RedissonClient,
) {
	private val log = LoggerFactory.getLogger(javaClass)
	private val http: HttpClient = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.build()
	private val stubCounter = AtomicInteger(0)

	/** RunPod Serverless endpoints use the async /run + /status/{id} API. */
	private val runpod: Boolean = props.baseUrl.contains("api.runpod.ai", ignoreCase = true)

	/**
	 * Sends the prompt to the model. Each piece of reply text is passed to onDelta.
	 * Returns the full reply text.
	 *
	 * RunPod returns the whole reply at once, so onDelta gets one call with the full text.
	 * OpenAI-compatible endpoints stream tokens as they arrive.
	 */
	fun streamChat(
		messages: List<GpuMessage>,
		samplerOverrides: Map<String, Double>,
		onDelta: (String) -> Unit,
	): String {
		if (props.stub) return stubReply(onDelta)
		if (!runpod) return callOpenAiStream(messages, samplerOverrides, onDelta)
		val reply = callRunPod(messages, samplerOverrides)
		if (reply.isNotEmpty()) onDelta(reply)
		return reply
	}

	/** Non-streaming style call used for background tasks such as memory summaries. */
	fun complete(
		messages: List<GpuMessage>,
		samplerOverrides: Map<String, Double>,
		stubResponse: String = "Stub summary of the story so far.",
	): String {
		if (props.stub) return stubResponse
		if (runpod) return callRunPod(messages, samplerOverrides)
		return callOpenAiStream(messages, samplerOverrides) { }
	}

	/** OpenAI request body. The model name is always sent in lowercase. */
	private fun openAiBody(messages: List<GpuMessage>, samplerOverrides: Map<String, Double>): Map<String, Any> =
		buildMap {
			put("model", props.model.trim().lowercase())
			put("messages", messages.map { mapOf("role" to it.role, "content" to it.content) })
			put("temperature", samplerOverrides["temperature"] ?: 0.85)
			put("max_tokens", (samplerOverrides["max_tokens"] ?: 512.0).toInt())
			for (key in listOf("top_p", "min_p", "repetition_penalty")) {
				samplerOverrides[key]?.let { put(key, it) }
			}
		}

	/**
	 * RunPod Serverless async flow: POST /run to queue the job, then GET /status/{id}
	 * every 1-2 s until COMPLETED or FAILED. A cold worker needs up to ~180 s to load.
	 */
	private fun callRunPod(
		messages: List<GpuMessage>,
		samplerOverrides: Map<String, Double>,
	): String {
		val root = props.baseUrl.trimEnd('/')
		val body = mapOf(
			"input" to mapOf(
				"openai_route" to "/v1/chat/completions",
				"openai_input" to openAiBody(messages, samplerOverrides),
			),
		)

		val submit = submitRunPodJob("$root/run", body)
		val jobId = submit.path("id").textValue()
			?: throw IllegalStateException("RunPod did not return a job id: ${submit.toString().take(300)}")
		log.info("RunPod job {} submitted ({})", jobId, submit.path("status").textValue() ?: "IN_QUEUE")
		if (submit.path("status").textValue()?.uppercase() == "COMPLETED") {
			logRunPodTimings(jobId, submit)
			return extractRunPodContent(submit.path("output"), jobId)
		}

		// A job that follows recent traffic finds a warm worker, so it gets a shorter wait.
		val waitSeconds = if (workerIsWarm()) props.warmWaitSeconds else props.coldWaitSeconds
		val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(waitSeconds)
		val minInterval = props.pollIntervalMs.coerceAtLeast(100)
		val maxInterval = props.pollMaxIntervalMs.coerceAtLeast(minInterval)
		var intervalMs = minInterval
		var failedPolls = 0

		while (System.nanoTime() < deadline) {
			Thread.sleep(intervalMs)
			intervalMs = (intervalMs * 3 / 2).coerceAtMost(maxInterval)
			val status = try {
				getJson("$root/status/$jobId")
			} catch (e: InterruptedException) {
				throw e
			} catch (e: Exception) {
				failedPolls += 1
				if (failedPolls <= MAX_POLL_ERRORS) {
					log.warn("RunPod status poll for job {} failed ({}): {}", jobId, failedPolls, e.message)
					continue
				}
				throw IllegalStateException("RunPod status check failed for job $jobId: ${e.message}", e)
			}
			failedPolls = 0
			val state = status.path("status").textValue()?.uppercase()
			when (state) {
				"COMPLETED" -> {
					logRunPodTimings(jobId, status)
					return extractRunPodContent(status.path("output"), jobId)
				}
				"FAILED", "CANCELLED", "TIMED_OUT" -> {
					val error = errorText(status.path("error"))
					throw IllegalStateException("RunPod job $jobId $state: $error")
				}
				else -> Unit // IN_QUEUE or IN_PROGRESS: keep polling
			}
		}
		runCatching { postEmpty("$root/cancel/$jobId") }
		throw IllegalStateException("RunPod job $jobId did not finish in ${waitSeconds}s")
	}

	/** A worker counts as warm when a reply finished within the warm window. */
	private fun workerIsWarm(): Boolean {
		val lastActive = runCatching {
			redisson.getBucket<Long>("vespera:gpu:last_active").get()
		}.getOrNull() ?: return false
		val nowSeconds = System.currentTimeMillis() / 1000
		return nowSeconds - lastActive <= props.warmWindowSeconds
	}

	private fun logRunPodTimings(jobId: String, status: JsonNode) {
		log.info(
			"RunPod job {} completed: queue/cold start {} ms, inference {} ms",
			jobId,
			status.path("delayTime").longValue(),
			status.path("executionTime").longValue(),
		)
	}

	private fun submitRunPodJob(url: String, body: Any): JsonNode {
		val payload = mapper.writeValueAsString(body)
		var lastError: Exception = IllegalStateException("RunPod /run failed")
		for (attempt in 1..MAX_SUBMIT_ATTEMPTS) {
			try {
				val request = jsonRequest(url)
					.POST(HttpRequest.BodyPublishers.ofString(payload))
					.build()
				val response = http.send(request, HttpResponse.BodyHandlers.ofString())
				val code = response.statusCode()
				if (code in 200..299) return mapper.readTree(response.body())
				val message = "RunPod /run returned HTTP $code: ${response.body().take(300)}"
				if (code !in 500..599 && code != 429) throw IllegalStateException(message)
				lastError = IllegalStateException(message)
			} catch (e: IOException) {
				lastError = e
			} catch (e: InterruptedException) {
				Thread.currentThread().interrupt()
				throw e
			}
			if (attempt < MAX_SUBMIT_ATTEMPTS) Thread.sleep(1000L * attempt)
		}
		throw lastError
	}

	private fun getJson(url: String): JsonNode {
		val builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
		if (props.apiKey.isNotBlank()) builder.header("Authorization", "Bearer ${props.apiKey}")
		val response = http.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString())
		if (response.statusCode() !in 200..299) {
			throw IllegalStateException("RunPod /status returned HTTP ${response.statusCode()}: ${response.body().take(300)}")
		}
		return mapper.readTree(response.body())
	}

	private fun postEmpty(url: String) {
		val request = jsonRequest(url)
			.POST(HttpRequest.BodyPublishers.noBody())
			.build()
		http.send(request, HttpResponse.BodyHandlers.discarding())
	}

	private fun jsonRequest(url: String): HttpRequest.Builder {
		val builder = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(30))
			.header("Content-Type", "application/json")
		if (props.apiKey.isNotBlank()) builder.header("Authorization", "Bearer ${props.apiKey}")
		return builder
	}

	/**
	 * Pulls the reply text out of the RunPod job output.
	 * /status returns output as an array with the OpenAI completion object inside.
	 */
	private fun extractRunPodContent(output: JsonNode, jobId: String): String {
		val node = firstOutput(output)
			?: throw IllegalStateException("RunPod job $jobId returned empty output")
		if (node.isString) {
			val text = node.textValue()
			val parsed = runCatching { mapper.readTree(text) }.getOrNull()
			if (parsed != null && parsed.has("choices")) return contentFromChoices(parsed, jobId)
			if (text.isNotBlank()) return text.trim()
			throw IllegalStateException("RunPod job $jobId returned empty text")
		}
		if (node.has("error")) {
			throw IllegalStateException("RunPod job $jobId failed: ${errorText(node.path("error"))}")
		}
		return contentFromChoices(node, jobId)
	}

	private fun firstOutput(output: JsonNode): JsonNode? {
		if (output.isMissingNode || output.isNull) return null
		if (output.isArray) {
			for (i in 0 until output.size()) {
				val item = output.get(i)
				if (item != null && !item.isNull) return item
			}
			return null
		}
		return output
	}

	private fun contentFromChoices(node: JsonNode, jobId: String): String {
		val choice = node.path("choices").path(0)
		val content = choice.path("message").path("content").textValue()
			?: choice.path("delta").path("content").textValue()
			?: choice.path("text").textValue()
		if (content.isNullOrBlank()) {
			throw IllegalStateException("RunPod job $jobId returned no reply text: ${node.toString().take(300)}")
		}
		return content.trim()
	}

	private fun errorText(error: JsonNode): String = when {
		error.isMissingNode || error.isNull -> "unknown error"
		error.isString -> error.textValue()
		else -> error.path("message").textValue() ?: error.toString().take(300)
	}

	/** Direct OpenAI-compatible endpoint with stream=true. */
	private fun callOpenAiStream(
		messages: List<GpuMessage>,
		samplerOverrides: Map<String, Double>,
		onDelta: (String) -> Unit,
	): String {
		val body = openAiBody(messages, samplerOverrides) + mapOf("stream" to true)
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

	companion object {
		private const val MAX_SUBMIT_ATTEMPTS = 3
		private const val MAX_POLL_ERRORS = 5
	}
}
