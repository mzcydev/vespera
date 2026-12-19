package com.vespera.control.api

import com.vespera.control.model.LoreEntry
import com.vespera.control.model.Lorebook
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.LorebookRepository
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

@RestController
@RequestMapping("/api/v1/lorebooks")
class LorebookController(
	private val lorebooks: LorebookRepository,
	private val characters: CharacterRepository,
	private val promptCompiler: PromptCompiler,
) {
	@GetMapping
	fun list(@RequestParam(required = false) characterId: String?): List<Lorebook> =
		when (characterId) {
			null -> lorebooks.findAll()
			"global" -> lorebooks.findByCharacterIdIsNull()
			else -> lorebooks.findByCharacterId(characterId)
		}

	@GetMapping("/{id}")
	fun get(@PathVariable id: String): Lorebook =
		lorebooks.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Lorebook not found") }

	@PostMapping
	fun create(@Valid @RequestBody req: LorebookRequest): ResponseEntity<Lorebook> {
		validateCharacter(req.characterId)
		val saved = lorebooks.save(req.toModel())
		promptCompiler.invalidateAll()
		return ResponseEntity.status(HttpStatus.CREATED).body(saved)
	}

	@PutMapping("/{id}")
	fun update(@PathVariable id: String, @Valid @RequestBody req: LorebookRequest): Lorebook {
		val existing = get(id)
		validateCharacter(req.characterId)
		val saved = lorebooks.save(req.toModel().copy(id = existing.id, createdAt = existing.createdAt))
		promptCompiler.invalidateAll()
		return saved
	}

	@DeleteMapping("/{id}")
	fun delete(@PathVariable id: String): ResponseEntity<Void> {
		if (!lorebooks.existsById(id)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Lorebook not found")
		}
		lorebooks.deleteById(id)
		promptCompiler.invalidateAll()
		return ResponseEntity.noContent().build()
	}

	private fun validateCharacter(characterId: String?) {
		if (characterId != null && !characters.existsById(characterId)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
		}
	}

	private fun LorebookRequest.toModel() = Lorebook(
		name = name,
		description = description,
		characterId = characterId,
		entries = entries.map {
			LoreEntry(
				keys = it.keys,
				content = it.content,
				constant = it.constant,
				caseSensitive = it.caseSensitive,
				priority = it.priority,
			)
		},
	)
}
