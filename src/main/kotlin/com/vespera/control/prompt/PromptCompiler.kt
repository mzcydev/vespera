package com.vespera.control.prompt

import com.vespera.control.model.Character
import com.vespera.control.model.Chat
import com.vespera.control.model.LoreEntry
import com.vespera.control.model.Message
import com.vespera.control.model.Persona
import com.vespera.control.repository.LorebookRepository
import com.vespera.control.reply.GpuMessage
import org.redisson.api.RMapCache
import org.redisson.api.RedissonClient
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.TimeUnit

@Component
class PromptCompiler(
	private val redisson: RedissonClient,
	private val mapper: ObjectMapper,
	private val lorebooks: LorebookRepository,
) {
	private val cache: RMapCache<String, String> by lazy { redisson.getMapCache("vespera:ctx") }

	fun compile(chat: Chat, character: Character, persona: Persona, messages: List<Message>): List<GpuMessage> {
		chat.id?.let { chatId ->
			cache[chatId]?.let { json ->
				return runCatching { mapper.readValue(json, Array<GpuMessage>::class.java).toList() }.getOrNull()
					?: build(chat, character, persona, messages).also { putCache(chatId, it) }
			}
		}
		val compiled = build(chat, character, persona, messages)
		chat.id?.let { putCache(it, compiled) }
		return compiled
	}

	fun invalidate(chatId: String) {
		cache.remove(chatId)
	}

	/** Lorebook edits can affect every chat, so clear the whole prompt cache. */
	fun invalidateAll() {
		cache.clear()
	}

	private fun putCache(chatId: String, messages: List<GpuMessage>) {
		cache.put(chatId, mapper.writeValueAsString(messages), 10, TimeUnit.MINUTES)
	}

	private fun build(chat: Chat, character: Character, persona: Persona, messages: List<Message>): List<GpuMessage> {
		val recent = messages.takeLast(WINDOW_MESSAGES).map { message ->
			GpuMessage(message.role, message.swipes.getOrElse(message.activeSwipeIndex) { message.swipes.firstOrNull() ?: "" })
		}
		val worldInfo = matchLore(character, recent)

		val system = buildString {
			append("You are ${character.name}. Stay in character and write the next reply only.\n")
			if (character.description.isNotBlank()) append("\nCharacter description:\n${character.description}\n")
			if (character.scenario.isNotBlank()) append("\nScenario:\n${character.scenario}\n")
			if (character.exampleDialogue.isNotBlank()) append("\nExample dialogue:\n${character.exampleDialogue}\n")
			if (character.preMemories.isNotEmpty()) {
				append("\nPre-memory (the character already knows this):\n")
				character.preMemories.forEach { (key, value) ->
					if (value.isNotBlank()) append("- $key: $value\n")
				}
			}
			append("\nUser persona: ${persona.name}\n")
			if (persona.description.isNotBlank()) append("${persona.description}\n")
			if (persona.appearance.isNotBlank()) append("Appearance: ${persona.appearance}\n")
			if (persona.backstory.isNotBlank()) append("Backstory: ${persona.backstory}\n")
			if (worldInfo.isNotEmpty()) {
				append("\nWorld info (only use when relevant):\n")
				worldInfo.forEach { append("- $it\n") }
			}
			if (chat.pinnedMemories.isNotEmpty()) {
				append("\nPinned memories (never forget):\n")
				chat.pinnedMemories.forEach { append("- $it\n") }
			}
			if (chat.worldInfo.isNotBlank()) {
				append("\nWorld info and rules for this chat:\n${chat.worldInfo.trim()}\n")
			}
			if (chat.rollingSummary.isNotBlank()) append("\nStory so far:\n${chat.rollingSummary}\n")
		}.trim()

		val result = mutableListOf<GpuMessage>()
		result.add(GpuMessage("system", system))
		result.addAll(recent)

		// Author's note: injected a few messages back so it shapes tone without breaking the scene.
		// A per-chat note replaces the character default.
		val authorNote = chat.authorNote.ifBlank { character.defaultAuthorNote }
		val depth = if (chat.authorNote.isNotBlank()) chat.authorNoteDepth else AUTHOR_NOTE_DEPTH
		if (authorNote.isNotBlank()) {
			val insertAt = maxOf(1, result.size - depth)
			result.add(insertAt, GpuMessage("system", "[Author's note: $authorNote]"))
		}
		return trimToBudget(result)
	}

	/**
	 * Keeps the prompt under the model context limit (8192 tokens, minus room for the reply).
	 * Drops the oldest conversation messages first. System messages and the newest user
	 * message are kept. If the system prompt alone is too big, it is cut to fit.
	 */
	private fun trimToBudget(messages: MutableList<GpuMessage>): List<GpuMessage> {
		while (estimateTokens(messages) > PROMPT_TOKEN_BUDGET && messages.count { it.role != "system" } > 1) {
			val index = messages.indexOfFirst { it.role != "system" }
			if (index < 0) break
			messages.removeAt(index)
		}
		if (estimateTokens(messages) > PROMPT_TOKEN_BUDGET) {
			val first = messages[0]
			val maxChars = PROMPT_TOKEN_BUDGET * CHARS_PER_TOKEN
			if (first.role == "system" && first.content.length > maxChars) {
				messages[0] = first.copy(content = first.content.take(maxChars))
			}
		}
		return messages
	}

	private fun estimateTokens(messages: List<GpuMessage>): Int =
		messages.sumOf { (it.content.length + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN }

	/**
	 * Returns the content of lorebook entries whose keys appear in the recent messages.
	 * Child/character lorebooks are checked together with global lorebooks.
	 * Matching repeats up to MAX_LORE_PASSES times, so an entry can trigger another entry.
	 */
	private fun matchLore(character: Character, recent: List<GpuMessage>): List<String> {
		val books = (lorebooks.findByCharacterId(character.id ?: "") + lorebooks.findByCharacterIdIsNull())
			.distinctBy { it.id }
		if (books.isEmpty()) return emptyList()

		val entries = books.flatMap { it.entries }.sortedByDescending { it.priority }
		if (entries.isEmpty()) return emptyList()

		val matched = LinkedHashSet<LoreEntry>()
		val scanText = StringBuilder(recent.joinToString("\n") { it.content })
		entries.filter { it.constant }.forEach { matched.add(it) }
		matched.forEach { scanText.append("\n").append(it.content) }

		repeat(MAX_LORE_PASSES) {
			val newly = entries.filter { entry ->
				entry !in matched && entry.keys.any { key ->
					key.isNotBlank() && scanText.contains(key, ignoreCase = !entry.caseSensitive)
				}
			}
			if (newly.isEmpty()) return@repeat
			newly.forEach {
				matched.add(it)
				scanText.append("\n").append(it.content)
			}
		}
		return matched.map { it.content }
	}

	companion object {
		const val WINDOW_MESSAGES = 25
		const val AUTHOR_NOTE_DEPTH = 2
		const val MAX_LORE_PASSES = 3

		/** Target prompt size in tokens. The model limit is 8192; the rest is left for the reply. */
		const val PROMPT_TOKEN_BUDGET = 6000
		const val CHARS_PER_TOKEN = 4
	}
}
