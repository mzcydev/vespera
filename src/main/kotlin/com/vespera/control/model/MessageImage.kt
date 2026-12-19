package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

/** One generated image per message (beta). The document id is the message id. */
@Document(collection = "message_images")
data class MessageImage(
	@Id val messageId: String,
	val contentType: String,
	val data: ByteArray,
	val prompt: String,
	val createdAt: Instant = Instant.now(),
)
