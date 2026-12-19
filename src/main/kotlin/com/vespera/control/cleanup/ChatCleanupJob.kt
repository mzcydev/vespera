package com.vespera.control.cleanup

import com.vespera.control.auth.UserRepository
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.MessageImageRepository
import com.vespera.control.repository.MessageRepository
import com.vespera.control.repository.NotificationRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Deletes chats that had no activity for 30 days. Premium users keep their chats.
 * Runs at startup and then every hour.
 */
@Service
class ChatCleanupJob(
	private val users: UserRepository,
	private val chats: ChatRepository,
	private val messages: MessageRepository,
	private val notifications: NotificationRepository,
	private val messageImages: MessageImageRepository,
	private val promptCompiler: PromptCompiler,
) {
	private val log = LoggerFactory.getLogger(javaClass)

	@Scheduled(initialDelay = 15_000, fixedDelay = 3_600_000)
	fun deleteOldChats() {
		val owner = users.findAll().firstOrNull() ?: return
		if (owner.premium) return
		val cutoff = Instant.now().minus(30, ChronoUnit.DAYS)
		val old = chats.findAll().filter { it.updatedAt.isBefore(cutoff) }
		old.forEach { chat ->
			val id = chat.id ?: return@forEach
			messages.findByChatIdOrderByCreatedAtAsc(id).forEach { message ->
				message.id?.let { msgId ->
					if (messageImages.existsById(msgId)) messageImages.deleteById(msgId)
				}
			}
			messages.deleteByChatId(id)
			notifications.deleteByChatId(id)
			chats.deleteById(id)
			promptCompiler.invalidate(id)
			log.info("Deleted old chat {} (last update {})", id, chat.updatedAt)
		}
	}
}
