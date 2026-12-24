package com.vespera.control.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

@Component
class GpuProperties(
	@Value("\${vespera.gpu.stub}") val stub: Boolean,
	@Value("\${vespera.gpu.base-url}") val baseUrl: String,
	@Value("\${vespera.gpu.api-key}") val apiKey: String,
	@Value("\${vespera.gpu.model}") val model: String,
	@Value("\${vespera.gpu.request-timeout-seconds}") val requestTimeoutSeconds: Long,
	@Value("\${vespera.gpu.poll-interval-ms}") val pollIntervalMs: Long,
	@Value("\${vespera.gpu.poll-max-interval-ms}") val pollMaxIntervalMs: Long,
	@Value("\${vespera.gpu.cold-wait-seconds}") val coldWaitSeconds: Long,
	@Value("\${vespera.gpu.warm-wait-seconds}") val warmWaitSeconds: Long,
	@Value("\${vespera.gpu.warm-window-seconds}") val warmWindowSeconds: Long,
)
