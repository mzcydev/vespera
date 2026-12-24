package com.vespera.control.api

import com.vespera.control.checkin.CheckInScheduler
import com.vespera.control.model.Chat
import com.vespera.control.model.Message
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.MessageRepository
import com.vespera.control.repository.NotificationRepository
import com.vespera.control.repository.PersonaRepository
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

@RestController
@RequestMapping("/api/v1/chats")
class ChatController(
	private val chats: ChatRepository,
	private val characters: CharacterRepository,
	private val personas: PersonaRepository,
	private val messages: MessageRepository,
	private val notifications: NotificationRepository,
	private val checkInScheduler: CheckInScheduler,
	private val promptCompiler: PromptCompiler,
) {
	@GetMapping
	fun list(@RequestParam(required = false) characterId: String?): List<Chat> =
		if (characterId != null) chats.findByCharacterId(characterId) else chats.findAll()

	@GetMapping("/{id}")
	fun get(@PathVariable id: String): Chat =
		chats.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found") }

	@PostMapping
	fun create(@Valid @RequestBody req: CreateChatRequest): ResponseEntity<Chat> {
		val character = characters.findById(req.characterId).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
		}
		if (!personas.existsById(req.personaId)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Persona not found")
		}
		val chat = chats.save(Chat(characterId = req.characterId, personaId = req.personaId, title = req.title))
		// Open the chat with the character's greeting (alternate greetings become swipes).
		val greetings = (listOf(character.firstMessage) + character.alternateGreetings)
			.filter { it.isNotBlank() }
		if (greetings.isNotEmpty()) {
			messages.save(
				Message(
					chatId = chat.id ?: "",
					parentId = null,
					role = "assistant",
					swipes = greetings,
					activeSwipeIndex = 0,
				)
			)
		}
		return ResponseEntity.status(HttpStatus.CREATED).body(chat)
	}

	@PatchMapping("/{id}")
	fun update(@PathVariable id: String, @Valid @RequestBody req: UpdateChatRequest): Chat {
		val existing = get(id)
		val updated = existing.copy(
			title = req.title ?: existing.title,
			rollingSummary = req.rollingSummary ?: existing.rollingSummary,
			pinnedMemories = req.pinnedMemories ?: existing.pinnedMemories,
			samplerOverrides = req.samplerOverrides ?: existing.samplerOverrides,
			authorNote = req.authorNote ?: existing.authorNote,
			worldInfo = req.worldInfo ?: existing.worldInfo,
			authorNoteDepth = req.authorNoteDepth ?: existing.authorNoteDepth,
			checkInEnabled = req.checkInEnabled ?: existing.checkInEnabled,
			checkInDelayHours = req.checkInDelayHours ?: existing.checkInDelayHours,
			updatedAt = Instant.now(),
		)
		val saved = chats.save(updated)
		promptCompiler.invalidate(id)
		if (saved.checkInEnabled && (!existing.checkInEnabled || existing.checkInDelayHours != saved.checkInDelayHours)) {
			checkInScheduler.schedule(id, saved.checkInDelayHours)
		}
		return saved
	}

	@DeleteMapping("/{id}")
	fun delete(@PathVariable id: String): ResponseEntity<Void> {
		if (!chats.existsById(id)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
		}
		messages.deleteByChatId(id)
		notifications.deleteByChatId(id)
		chats.deleteById(id)
		promptCompiler.invalidate(id)
		return ResponseEntity.noContent().build()
	}
}
