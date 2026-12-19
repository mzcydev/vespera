package com.vespera.control.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

@Component
class ImageGenProperties(
	@Value("\${vespera.imagegen.enabled}") val enabled: Boolean,
	@Value("\${vespera.imagegen.base-url}") val baseUrl: String,
	@Value("\${vespera.imagegen.model}") val model: String,
	@Value("\${vespera.imagegen.width}") val width: Int,
	@Value("\${vespera.imagegen.height}") val height: Int,
	@Value("\${vespera.imagegen.timeout-seconds}") val timeoutSeconds: Long,
)
