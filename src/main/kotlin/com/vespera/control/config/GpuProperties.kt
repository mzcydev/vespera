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
)
