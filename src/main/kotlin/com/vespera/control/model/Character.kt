package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

@Document(collection = "characters")
data class Character(
	@Id val id: String? = null,
	val name: String,
	val description: String = "",
	val scenario: String = "",
	val firstMessage: String = "",
	val alternateGreetings: List<String> = emptyList(),
	val exampleDialogue: String = "",
	val tags: List<String> = emptyList(),
	val avatarUrl: String? = null,
	/** Optional starting knowledge, for example likes, dislikes, habits. Key = label, value = text. */
	val preMemories: Map<String, String> = emptyMap(),
	val defaultAuthorNote: String = "",
	val createdAt: Instant = Instant.now(),
	val updatedAt: Instant = Instant.now(),
)
