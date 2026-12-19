package com.vespera.control.api

import com.vespera.control.config.ImageGenProperties
import com.vespera.control.image.ImageGenClient
import com.vespera.control.model.Chat
import com.vespera.control.model.Message
import com.vespera.control.model.MessageImage
import com.vespera.control.prompt.MessagePath
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.MessageImageRepository
import com.vespera.control.repository.MessageRepository
import jakarta.validation.Valid
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

@RestController
@RequestMapping("/api/v1")
class MessageController(
	private val messages: MessageRepository,
	private val chats: ChatRepository,
	private val characters: CharacterRepository,
	private val messageImages: MessageImageRepository,
	private val imageGen: ImageGenClient,
	private val imageGenProps: ImageGenProperties,
	private val promptCompiler: PromptCompiler,
) {
	@GetMapping("/chats/{chatId}/messages")
	fun list(@PathVariable chatId: String): List<Message> {
		requireChat(chatId)
		return messages.findByChatIdOrderByCreatedAtAsc(chatId)
	}

	@PostMapping("/chats/{chatId}/messages")
	fun create(@PathVariable chatId: String, @Valid @RequestBody req: CreateMessageRequest): ResponseEntity<Message> {
		requireChat(chatId)
		if (req.parentId != null && messages.findByIdAndChatId(req.parentId, chatId).isEmpty) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Parent message not found in this chat")
		}
		val message = Message(
			chatId = chatId,
			parentId = req.parentId,
			role = req.role,
			swipes = listOf(req.content),
			activeSwipeIndex = 0,
		)
		return ResponseEntity.status(HttpStatus.CREATED).body(messages.save(message))
	}

	@PatchMapping("/messages/{id}")
	fun update(@PathVariable id: String, @Valid @RequestBody req: UpdateMessageRequest): Message {
		val existing = messages.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found")
		}
		val index = existing.activeSwipeIndex
		val swipes = existing.swipes.mapIndexed { i, text -> if (i == index) req.content else text }
		promptCompiler.invalidate(existing.chatId)
		return messages.save(existing.copy(swipes = swipes, updatedAt = Instant.now()))
	}

	@PatchMapping("/messages/{id}/swipe")
	fun selectSwipe(@PathVariable id: String, @Valid @RequestBody req: SelectSwipeRequest): Message {
		val existing = messages.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found")
		}
		if (req.activeSwipeIndex !in existing.swipes.indices) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Swipe index out of range")
		}
		val updated = messages.save(
			existing.copy(activeSwipeIndex = req.activeSwipeIndex, updatedAt = Instant.now())
		)
		promptCompiler.invalidate(existing.chatId)
		return updated
	}

	@DeleteMapping("/messages/{id}")
	fun delete(@PathVariable id: String): ResponseEntity<Void> {
		val existing = messages.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found")
		}
		messages.deleteById(id)
		if (messageImages.existsById(id)) messageImages.deleteById(id)
		promptCompiler.invalidate(existing.chatId)
		return ResponseEntity.noContent().build()
	}

	/**
	 * Image generation (beta): draws the active text of this message and stores
	 * the image (one per message). A second call makes a new image.
	 */
	@PostMapping("/messages/{id}/image")
	fun generateImage(@PathVariable id: String): Message {
		val existing = messages.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found")
		}
		if (!imageGenProps.enabled) {
			throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image generation is off.")
		}
		val text = existing.swipes.getOrElse(existing.activeSwipeIndex) { existing.swipes.firstOrNull() ?: "" }.trim()
		if (text.isBlank()) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Message has no text to draw.")
		}
		val image = imageGen.generate(buildImagePrompt(text, existing.chatId))
			?: throw ResponseStatusException(HttpStatus.BAD_GATEWAY, "Image generation failed. Try again.")
		messageImages.save(
			MessageImage(
				messageId = id,
				contentType = image.first,
				data = image.second,
				prompt = text.take(600),
			)
		)
		val url = "/api/v1/messages/$id/image"
		return if (existing.imageUrl == url) existing else messages.save(existing.copy(imageUrl = url, updatedAt = Instant.now()))
	}

	@GetMapping("/messages/{id}/image")
	fun getImage(@PathVariable id: String): ResponseEntity<ByteArray> {
		val stored = messageImages.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Message image not found")
		}
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(stored.contentType))
			.cacheControl(CacheControl.noStore())
			.body(stored.data)
	}

	private fun buildImagePrompt(text: String, chatId: String): String {
		val clean = text.replace(Regex("\\s+"), " ").trim().take(600)
		val character = chats.findById(chatId)
			.flatMap { chat -> characters.findById(chat.characterId) }
			.orElse(null)
		val style = "Digital illustration, cinematic lighting, detailed, no text. Scene: $clean"
		return if (character == null || character.description.isBlank()) {
			style
		} else {
			"$style Character (${character.name}): ${character.description.replace(Regex("\\s+"), " ").take(200)}"
		}
	}

	/**
	 * Creates a new chat that copies the path from the first message to [id].
	 * The new branch starts from that point, so the story can continue differently.
	 */
	@PostMapping("/messages/{id}/fork")
	fun fork(@PathVariable id: String, @RequestBody(required = false) req: ForkChatRequest?): ResponseEntity<Chat> {
		val target = messages.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found")
		}
		val source = chats.findById(target.chatId).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
		}
		val all = messages.findByChatIdOrderByCreatedAtAsc(target.chatId)
		val path = MessagePath.pathTo(all, target)
		val title = req?.title?.takeIf { it.isNotBlank() } ?: source.title
		val now = Instant.now()
		val created = chats.save(
			source.copy(
				id = null,
				title = title,
				rollingSummary = "",
				summarizedMessageCount = 0,
				forkedFromChatId = source.id,
				forkedFromMessageId = target.id,
				createdAt = now,
				updatedAt = now,
			)
		)
		val newChatId = created.id!!
		var parentId: String? = null
		path.forEach { original ->
			val copy = messages.save(
				Message(
					chatId = newChatId,
					parentId = parentId,
					role = original.role,
					swipes = original.swipes,
					activeSwipeIndex = original.activeSwipeIndex,
					createdAt = original.createdAt,
					updatedAt = now,
				)
			)
			parentId = copy.id
		}
		// Old messages in the copy count as already handled; a new summary runs after summary-every new messages.
		val savedChat = chats.save(created.copy(summarizedMessageCount = path.size))
		promptCompiler.invalidate(newChatId)
		return ResponseEntity.status(HttpStatus.CREATED).body(savedChat)
	}

	private fun requireChat(chatId: String) {
		if (!chats.existsById(chatId)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
		}
	}
}
