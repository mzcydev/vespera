package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

/** A public share token for one character. The id is the random token. */
@Document(collection = "shares")
data class Share(
	@Id val id: String,
	@Indexed val characterId: String,
	val createdAt: Instant = Instant.now(),
)

/** A reusable prompt snippet (author note, world info, rule set). */
@Document(collection = "templates")
data class PromptTemplate(
	@Id val id: String? = null,
	val name: String,
	val text: String,
	val category: String = "",
	val createdAt: Instant = Instant.now(),
	val updatedAt: Instant = Instant.now(),
)
