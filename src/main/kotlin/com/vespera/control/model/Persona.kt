package com.vespera.control.model

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

@Document(collection = "personas")
data class Persona(
	@Id val id: String? = null,
	val name: String,
	val description: String = "",
	val appearance: String = "",
	val backstory: String = "",
	val tags: List<String> = emptyList(),
	val preferences: List<String> = emptyList(),
	@param:JsonProperty("isDefault") @get:JsonProperty("isDefault")
	val isDefault: Boolean = false,
	val createdAt: Instant = Instant.now(),
	val updatedAt: Instant = Instant.now(),
)
