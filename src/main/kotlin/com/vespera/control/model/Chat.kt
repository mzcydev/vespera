package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

@Document(collection = "chats")
data class Chat(
	@Id val id: String? = null,
	@Indexed val characterId: String,
	val personaId: String,
	val title: String = "",
	val rollingSummary: String = "",
	/** Number of messages already folded into rollingSummary. */
	val summarizedMessageCount: Int = 0,
	val pinnedMemories: List<String> = emptyList(),
	val samplerOverrides: Map<String, Double> = emptyMap(),
	/** Per-chat Author's Note. When blank, the character default is used. */
	val authorNote: String = "",
	/** Per-chat world info and rules. Always added to the system prompt. */
	val worldInfo: String = "",
	/** How many messages back the Author's Note is placed. */
	val authorNoteDepth: Int = 2,
	/** Set when this chat was forked from a message in another chat. */
	val forkedFromChatId: String? = null,
	val forkedFromMessageId: String? = null,
	/** When true, the character may send a check-in message after idle time. */
	val checkInEnabled: Boolean = false,
	val checkInDelayHours: Int = 24,
	val createdAt: Instant = Instant.now(),
	val updatedAt: Instant = Instant.now(),
)
