package com.vespera.control.api

import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern

data class CharacterRequest(
	@field:NotBlank val name: String,
	val description: String = "",
	val scenario: String = "",
	val firstMessage: String = "",
	val alternateGreetings: List<String> = emptyList(),
	val exampleDialogue: String = "",
	val tags: List<String> = emptyList(),
	val avatarUrl: String? = null,
	val preMemories: Map<String, String> = emptyMap(),
	val defaultAuthorNote: String = "",
)

data class PersonaRequest(
	@field:NotBlank val name: String,
	val description: String = "",
	val appearance: String = "",
	val backstory: String = "",
	val tags: List<String> = emptyList(),
	val preferences: List<String> = emptyList(),
	val isDefault: Boolean = false,
)

data class CreateChatRequest(
	@field:NotBlank val characterId: String,
	@field:NotBlank val personaId: String,
	val title: String = "",
)

data class UpdateChatRequest(
	val title: String? = null,
	val rollingSummary: String? = null,
	val pinnedMemories: List<String>? = null,
	val samplerOverrides: Map<String, Double>? = null,
	val authorNote: String? = null,
	val worldInfo: String? = null,
	@field:Min(0) @field:Max(20) val authorNoteDepth: Int? = null,
	val checkInEnabled: Boolean? = null,
	@field:Min(1) @field:Max(168) val checkInDelayHours: Int? = null,
)

data class CreateMessageRequest(
	@field:NotBlank
	@field:Pattern(regexp = "user|assistant|system", message = "role must be user, assistant or system")
	val role: String,
	@field:NotBlank val content: String,
	val parentId: String? = null,
)

data class UpdateMessageRequest(
	@field:NotBlank val content: String,
)

data class ReplyRequest(
	@field:NotBlank val content: String,
)

data class SelectSwipeRequest(
	@field:Min(0) val activeSwipeIndex: Int,
)

data class ForkChatRequest(
	val title: String? = null,
)

data class RegisterDeviceRequest(
	@field:NotBlank val token: String,
	val platform: String = "android",
)

data class LoreEntryRequest(
	val keys: List<String> = emptyList(),
	@field:NotBlank val content: String,
	val constant: Boolean = false,
	val caseSensitive: Boolean = false,
	val priority: Int = 0,
)

data class LorebookRequest(
	@field:NotBlank val name: String,
	val description: String = "",
	val characterId: String? = null,
	@field:Valid val entries: List<LoreEntryRequest> = emptyList(),
)
