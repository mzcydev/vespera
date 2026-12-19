package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

@Document(collection = "notifications")
data class Notification(
	@Id val id: String? = null,
	val chatId: String,
	val characterId: String,
	val title: String,
	val body: String,
	val read: Boolean = false,
	val createdAt: Instant = Instant.now(),
)
