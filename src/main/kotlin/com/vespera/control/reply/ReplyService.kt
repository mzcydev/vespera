package com.vespera.control.reply

import com.vespera.control.checkin.CheckInScheduler
import com.vespera.control.model.Message
import com.vespera.control.prompt.MessagePath
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.MessageRepository
import com.vespera.control.repository.PersonaRepository
import com.vespera.control.summary.SummaryScheduler
import org.redisson.api.RedissonClient
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import java.time.Instant
import java.util.concurrent.TimeUnit

@Service
class ReplyService(
	private val chats: ChatRepository,
	private val characters: CharacterRepository,
	private val personas: PersonaRepository,
	private val messages: MessageRepository,
	private val promptCompiler: PromptCompiler,
	private val gpuClient: GpuClient,
	private val redisson: RedissonClient,
	private val summaryScheduler: SummaryScheduler,
	private val checkInScheduler: CheckInScheduler,
) {
	fun requireChat(chatId: String) {
		if (!chats.existsById(chatId)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
		}
	}

	fun requireAssistantMessage(messageId: String): Message {
		val message = messages.findById(messageId).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found")
		}
		if (message.role != "assistant") {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Only assistant messages can have swipes")
		}
		if (message.parentId == null) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Message has no parent prompt to reply to")
		}
		return message
	}

	/**
	 * Saves the user message, streams the model reply, and saves the assistant message.
	 * A per-chat Redisson lock stops two generations from running on the same chat.
	 */
	fun streamReply(chatId: String, content: String, onDelta: (String) -> Unit): Message {
		requireChat(chatId)
		val lock = redisson.getLock("vespera:lock:chat:$chatId")
		if (!lock.tryLock(5, 120, TimeUnit.SECONDS)) {
			throw ResponseStatusException(HttpStatus.CONFLICT, "A reply is already being generated for this chat")
		}
		try {
			val chat = chats.findById(chatId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
			}
			val character = characters.findById(chat.characterId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
			}
			val persona = personas.findById(chat.personaId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Persona not found")
			}

			val existing = messages.findByChatIdOrderByCreatedAtAsc(chatId)
			val history = MessagePath.activePath(existing)
			val userMessage = messages.save(
				Message(chatId = chatId, parentId = history.lastOrNull()?.id, role = "user", swipes = listOf(content))
			)
			promptCompiler.invalidate(chatId)

			val prompt = promptCompiler.compile(chat, character, persona, history + userMessage)
			val reply = gpuClient.streamChat(prompt, chat.samplerOverrides, onDelta).trim()

			val assistantMessage = messages.save(
				Message(chatId = chatId, parentId = userMessage.id, role = "assistant", swipes = listOf(reply))
			)
			chats.save(chat.copy(updatedAt = Instant.now()))
			promptCompiler.invalidate(chatId)
			redisson.getBucket<Long>("vespera:gpu:last_active").set(System.currentTimeMillis() / 1000)
			summaryScheduler.scheduleIfNeeded(chatId, existing.size + 2, chat.summarizedMessageCount)
			if (chat.checkInEnabled) checkInScheduler.schedule(chatId, chat.checkInDelayHours)
			return assistantMessage
		} finally {
			if (lock.isHeldByCurrentThread) lock.unlock()
		}
	}

	/**
	 * Generates an alternate reply for an assistant message's parent user message.
	 * The new text is added as a new swipe and becomes the active swipe.
	 */
	fun streamSwipe(messageId: String, onDelta: (String) -> Unit): Message {
		val target = requireAssistantMessage(messageId)
		val chatId = target.chatId
		val lock = redisson.getLock("vespera:lock:chat:$chatId")
		if (!lock.tryLock(5, 120, TimeUnit.SECONDS)) {
			throw ResponseStatusException(HttpStatus.CONFLICT, "A reply is already being generated for this chat")
		}
		try {
			val existing = messages.findById(messageId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found")
			}
			val chat = chats.findById(chatId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
			}
			val character = characters.findById(chat.characterId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
			}
			val persona = personas.findById(chat.personaId).orElseThrow {
				ResponseStatusException(HttpStatus.NOT_FOUND, "Persona not found")
			}
			val all = messages.findByChatIdOrderByCreatedAtAsc(chatId)
			val parent = all.firstOrNull { it.id == existing.parentId }
				?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Parent message not found")
			promptCompiler.invalidate(chatId)
			val prompt = promptCompiler.compile(chat, character, persona, MessagePath.pathTo(all, parent))
			val reply = gpuClient.streamChat(prompt, chat.samplerOverrides, onDelta).trim()

			val updated = existing.copy(
				swipes = existing.swipes + reply,
				activeSwipeIndex = existing.swipes.size,
				updatedAt = Instant.now(),
			)
			val saved = messages.save(updated)
			promptCompiler.invalidate(chatId)
			redisson.getBucket<Long>("vespera:gpu:last_active").set(System.currentTimeMillis() / 1000)
			return saved
		} finally {
			if (lock.isHeldByCurrentThread) lock.unlock()
		}
	}

}
