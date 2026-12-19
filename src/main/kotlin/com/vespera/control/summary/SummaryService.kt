package com.vespera.control.summary

import com.vespera.control.model.Chat
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.reply.GpuClient
import com.vespera.control.reply.GpuMessage
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.MessageRepository
import org.redisson.api.RedissonClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.concurrent.TimeUnit

@Service
class SummaryService(
	private val chats: ChatRepository,
	private val messages: MessageRepository,
	private val gpuClient: GpuClient,
	private val promptCompiler: PromptCompiler,
	private val redisson: RedissonClient,
	@Value("\${vespera.memory.summary-every}") private val summaryEvery: Int,
) {
	private val log = LoggerFactory.getLogger(javaClass)

	/**
	 * Updates chat.rollingSummary with a short digest of messages added since the last summary.
	 * Returns null when nothing needed to be summarized (unless force is true).
	 */
	fun summarize(chatId: String, force: Boolean = false): Chat? {
		val chat = chats.findById(chatId).orElse(null) ?: return null
		val lock = redisson.getLock("vespera:lock:chat:$chatId")
		if (!lock.tryLock(5, 120, TimeUnit.SECONDS)) {
			log.warn("Summary skipped for chat {}: chat is busy", chatId)
			return null
		}
		try {
			val fresh = chats.findById(chatId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
			}
			val all = messages.findByChatIdOrderByCreatedAtAsc(chatId)
			val from = fresh.summarizedMessageCount.coerceIn(0, all.size)
			val pending = all.size - from
			if (pending <= 0 || (!force && pending < summaryEvery)) return fresh

			val recent = all.takeLast(MAX_TRANSCRIPT_MESSAGES).joinToString("\n") { message ->
				val text = message.swipes.getOrElse(message.activeSwipeIndex) { message.swipes.firstOrNull() ?: "" }
				"${message.role}: $text"
			}
			val prompt = buildList {
				add(
					GpuMessage(
						"system",
						"You summarize roleplay conversations. Write a short third-person 'Story so far' in 3-5 sentences. " +
							"Include important events, relationships, and promises. Do not write dialogue.",
					)
				)
				if (fresh.rollingSummary.isNotBlank()) {
					add(GpuMessage("user", "Previous summary:\n${fresh.rollingSummary}"))
				}
				add(GpuMessage("user", "New messages:\n$recent"))
			}
			val summary = gpuClient.complete(prompt, mapOf("temperature" to 0.3, "max_tokens" to 300.0)).trim()
			if (summary.isBlank()) return fresh

			val saved = chats.save(
				fresh.copy(
					rollingSummary = summary,
					summarizedMessageCount = all.size,
					updatedAt = Instant.now(),
				)
			)
			promptCompiler.invalidate(chatId)
			log.info("Summary updated for chat {} ({} of {} messages)", chatId, all.size, all.size)
			return saved
		} finally {
			if (lock.isHeldByCurrentThread) lock.unlock()
		}
	}

	companion object {
		const val MAX_TRANSCRIPT_MESSAGES = 60
	}
}
