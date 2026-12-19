package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

@Document(collection = "messages")
data class Message(
	@Id val id: String? = null,
	@Indexed val chatId: String,
	val parentId: String? = null,
	val role: String,
	val swipes: List<String> = emptyList(),
	val activeSwipeIndex: Int = 0,
	val tokenCount: Int? = null,
	/** Path of the generated image for this message (beta), e.g. /api/v1/messages/{id}/image. */
	val imageUrl: String? = null,
	val createdAt: Instant = Instant.now(),
	val updatedAt: Instant = Instant.now(),
)
