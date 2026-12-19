package com.vespera.control.api

import com.vespera.control.model.Persona
import com.vespera.control.repository.PersonaRepository
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/v1/personas")
class PersonaController(private val personas: PersonaRepository) {

	@GetMapping
	fun list(): List<Persona> = personas.findAll()

	@GetMapping("/{id}")
	fun get(@PathVariable id: String): Persona =
		personas.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Persona not found") }

	@PostMapping
	fun create(@Valid @RequestBody req: PersonaRequest): ResponseEntity<Persona> {
		if (req.isDefault) clearDefaultExcept(null)
		val created = personas.save(req.toModel())
		return ResponseEntity.status(HttpStatus.CREATED).body(created)
	}

	@PutMapping("/{id}")
	fun update(@PathVariable id: String, @Valid @RequestBody req: PersonaRequest): Persona {
		val existing = get(id)
		if (req.isDefault) clearDefaultExcept(existing.id)
		val updated = req.toModel().copy(id = existing.id, createdAt = existing.createdAt)
		return personas.save(updated)
	}

	private fun clearDefaultExcept(keepId: String?) {
		val others = personas.findAll().filter { it.isDefault && it.id != keepId }
		if (others.isNotEmpty()) {
			personas.saveAll(others.map { it.copy(isDefault = false, updatedAt = java.time.Instant.now()) })
		}
	}

	@DeleteMapping("/{id}")
	fun delete(@PathVariable id: String): ResponseEntity<Void> {
		if (!personas.existsById(id)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Persona not found")
		}
		personas.deleteById(id)
		return ResponseEntity.noContent().build()
	}

	private fun PersonaRequest.toModel() = Persona(
		name = name,
		description = description,
		appearance = appearance,
		backstory = backstory,
		tags = tags,
		preferences = preferences,
		isDefault = isDefault,
	)
}
