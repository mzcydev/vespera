package com.vespera.control.api

import com.vespera.control.model.Character
import com.vespera.control.model.Chat
import com.vespera.control.model.Lorebook
import com.vespera.control.model.Message
import com.vespera.control.model.Persona
import com.vespera.control.model.PromptTemplate
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.LorebookRepository
import com.vespera.control.repository.MessageRepository
import com.vespera.control.repository.PersonaRepository
import com.vespera.control.repository.PromptTemplateRepository
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@RestController
@RequestMapping("/api/v1/export")
class ExportController(
	private val characters: CharacterRepository,
	private val personas: PersonaRepository,
	private val chats: ChatRepository,
	private val messages: MessageRepository,
	private val lorebooks: LorebookRepository,
	private val templates: PromptTemplateRepository,
) {
	/** Downloads all account data as one JSON file. Images are not included, only their paths. */
	@GetMapping
	fun export(): ResponseEntity<Map<String, Any?>> {
		val allChats = chats.findAll().sortedBy { it.createdAt }
		val messagesByChat = LinkedHashMap<String, List<Message>>()
		allChats.forEach { chat ->
			val id = chat.id ?: return@forEach
			messagesByChat[id] = messages.findByChatIdOrderByCreatedAtAsc(id)
		}
		val now = Instant.now()
		val data = linkedMapOf<String, Any?>(
			"app" to "Vespera",
			"formatVersion" to 1,
			"exportedAt" to now,
			"characters" to characters.findAll().sortedBy { it.createdAt },
			"personas" to personas.findAll().sortedBy { it.createdAt },
			"chats" to allChats,
			"messages" to messagesByChat,
			"lorebooks" to lorebooks.findAll().sortedBy { it.createdAt },
			"templates" to templates.findAll().sortedBy { it.createdAt },
		)
		val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC).format(now)
		return ResponseEntity.ok()
			.contentType(MediaType.APPLICATION_JSON)
			.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"vespera-export-$stamp.json\"")
			.body(data)
	}
}
