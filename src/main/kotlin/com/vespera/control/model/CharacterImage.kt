package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

/** Stores one avatar image per character. The document id is the character id. */
@Document(collection = "character_images")
data class CharacterImage(
	@Id val characterId: String,
	val contentType: String,
	val data: ByteArray,
	val updatedAt: Instant = Instant.now(),
)
