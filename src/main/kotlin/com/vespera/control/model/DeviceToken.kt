package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

/** A phone push token for check-in notifications. */
@Document(collection = "devices")
data class DeviceToken(
	@Id val id: String? = null,
	@Indexed(unique = true) val token: String,
	val platform: String = "android",
	val createdAt: Instant = Instant.now(),
)
