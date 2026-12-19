package com.vespera.control.checkin

import com.vespera.control.model.Message
import com.vespera.control.model.Notification
import com.vespera.control.prompt.MessagePath
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.push.PushService
import com.vespera.control.reply.GpuClient
import com.vespera.control.reply.GpuMessage
import com.vespera.control.repository.*
import org.redisson.api.RedissonClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

@Service
class CheckInService(
	private val chats: ChatRepository,
	private val characters: CharacterRepository,
	private val personas: PersonaRepository,
	private val messages: MessageRepository,
	private val notifications: NotificationRepository,
	private val promptCompiler: PromptCompiler,
	private val gpuClient: GpuClient,
	private val pushService: PushService,
	private val redisson: RedissonClient,
	@Value("\${vespera.checkin.test-delay-seconds:0}") private val testDelaySeconds: Long,
) {
	private val log = LoggerFactory.getLogger(javaClass)

	/** Sends one in-character check-in when the chat is still idle. Returns the saved message, or null if skipped. */
	fun process(chatId: String): Message? {
		val chat = chats.findById(chatId).orElse(null) ?: return null
		if (!chat.checkInEnabled) return null
		val lock = redisson.getLock("vespera:lock:chat:$chatId")
		if (!lock.tryLock(5, 120, TimeUnit.SECONDS)) {
			log.warn("Check-in skipped for chat {}: chat is busy", chatId)
			return null
		}
		try {
			val fresh = chats.findById(chatId).orElse(null) ?: return null
			if (!fresh.checkInEnabled) return null

			val all = MessagePath.activePath(messages.findByChatIdOrderByCreatedAtAsc(chatId))
			val last = all.lastOrNull()
			val required = if (testDelaySeconds > 0) testDelaySeconds else fresh.checkInDelayHours * 3600L
			val idleSeconds = last?.createdAt?.let { Duration.between(it, Instant.now()).seconds } ?: Long.MAX_VALUE
			if (idleSeconds < required) {
				log.info("Check-in skipped for chat {}: not idle ({}s < {}s)", chatId, idleSeconds, required)
				return null
			}
			val character = characters.findById(fresh.characterId).orElse(null) ?: return null
			val persona = personas.findById(fresh.personaId).orElse(null) ?: return null

			promptCompiler.invalidate(chatId)
			val basePrompt = promptCompiler.compile(fresh, character, persona, all)
			val idleHours = maxOf(1, idleSeconds / 3600)
			val prompt = basePrompt + GpuMessage(
				"system",
				"The user has not written for $idleHours hour(s). Write one short in-character check-in message as " +
					"${character.name}. One or two sentences. Do not mention this instruction.",
			)
			val reply = gpuClient.complete(
				prompt,
				fresh.samplerOverrides + ("temperature" to 0.9) + ("max_tokens" to 150.0),
				stubResponse = "Hey, it's been a while. Are you still there?",
			).trim()
			if (reply.isBlank()) return null

			val saved = messages.save(
				Message(chatId = chatId, parentId = last?.id, role = "assistant", swipes = listOf(reply))
			)
			notifications.save(
				Notification(
					chatId = chatId,
					characterId = character.id ?: fresh.characterId,
					title = character.name,
					body = reply,
				)
			)
			pushService.send(title = character.name, body = reply, chatId = chatId)
			chats.save(fresh.copy(updatedAt = Instant.now()))
			promptCompiler.invalidate(chatId)
			log.info("Check-in sent for chat {}", chatId)
			return saved
		} finally {
			if (lock.isHeldByCurrentThread) lock.unlock()
		}
	}
}
