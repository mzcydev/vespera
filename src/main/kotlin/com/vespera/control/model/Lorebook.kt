package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant
import java.util.UUID

data class LoreEntry(
	val id: String = UUID.randomUUID().toString(),
	val keys: List<String> = emptyList(),
	val content: String,
	val constant: Boolean = false,
	val caseSensitive: Boolean = false,
	val priority: Int = 0,
)

@Document(collection = "lorebooks")
data class Lorebook(
	@Id val id: String? = null,
	val name: String,
	val description: String = "",
	/** Null means the lorebook is global and applies to every character. */
	@Indexed val characterId: String? = null,
	val entries: List<LoreEntry> = emptyList(),
	val createdAt: Instant = Instant.now(),
	val updatedAt: Instant = Instant.now(),
)
