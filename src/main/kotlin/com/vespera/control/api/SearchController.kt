package com.vespera.control.api

import com.vespera.control.model.Chat
import com.vespera.control.model.Message
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.MessageRepository
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

data class MessageSearchResult(
	val chatId: String,
	val chatTitle: String,
	val characterId: String?,
	val characterName: String,
	val messageId: String?,
	val role: String,
	val snippet: String,
	val createdAt: Instant,
)

@RestController
@RequestMapping("/api/v1/search")
class SearchController(
	private val chats: ChatRepository,
	private val characters: CharacterRepository,
	private val messages: MessageRepository,
) {
	/** Searches message text in all chats. Returns newest matches first. */
	@GetMapping
	fun search(@RequestParam(required = false) q: String?): List<MessageSearchResult> {
		val query = q?.trim().orEmpty()
		if (query.isEmpty()) return emptyList()
		val chatList = chats.findAll().associateBy { it.id }
		val charactersById = characters.findAll().associateBy { it.id }
		val results = mutableListOf<MessageSearchResult>()
		for (chat in chatList.values) {
			val chatId = chat.id ?: continue
			val character = chat.characterId.let { charactersById[it] }
			val found = messages.findByChatIdOrderByCreatedAtAsc(chatId)
				.mapNotNull { message -> match(message, query)?.let { snippet -> message to snippet } }
				.sortedByDescending { it.first.createdAt }
			for ((message, snippet) in found) {
				results.add(
					MessageSearchResult(
						chatId = chatId,
						chatTitle = chat.title,
						characterId = chat.characterId,
						characterName = character?.name ?: "Character",
						messageId = message.id,
						role = message.role,
						snippet = snippet,
						createdAt = message.createdAt,
					)
				)
			}
		}
		return results.sortedByDescending { it.createdAt }.take(MAX_RESULTS)
	}

	private fun match(message: Message, query: String): String? {
		val text = message.swipes.getOrElse(message.activeSwipeIndex) { message.swipes.firstOrNull() ?: "" }
		val index = text.indexOf(query, ignoreCase = true)
		if (index < 0) return null
		val start = maxOf(0, index - 60)
		val end = minOf(text.length, index + query.length + 90)
		val startText = if (start > 0) "..." else ""
		val endText = if (end < text.length) "..." else ""
		return startText + text.substring(start, end).replace(Regex("\\s+"), " ").trim() + endText
	}

	companion object {
		const val MAX_RESULTS = 100
	}
}
