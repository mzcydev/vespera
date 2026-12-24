package com.vespera.control.api

import com.vespera.control.model.PromptTemplate
import com.vespera.control.repository.PromptTemplateRepository
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

data class TemplateRequest(
	@field:NotBlank val name: String,
	@field:NotBlank val text: String,
	val category: String = "",
)

@RestController
@RequestMapping("/api/v1/templates")
class TemplateController(
	private val templates: PromptTemplateRepository,
) {
	@GetMapping
	fun list(): List<PromptTemplate> = templates.findAll().sortedBy { it.name.lowercase() }

	@PostMapping
	fun create(@Valid @RequestBody req: TemplateRequest): ResponseEntity<PromptTemplate> {
		val now = Instant.now()
		val saved = templates.save(
			PromptTemplate(name = req.name.trim(), text = req.text.trim(), category = req.category.trim(), createdAt = now, updatedAt = now)
		)
		return ResponseEntity.status(HttpStatus.CREATED).body(saved)
	}

	@PutMapping("/{id}")
	fun update(@PathVariable id: String, @Valid @RequestBody req: TemplateRequest): PromptTemplate {
		val existing = get(id)
		return templates.save(
			existing.copy(name = req.name.trim(), text = req.text.trim(), category = req.category.trim(), updatedAt = Instant.now())
		)
	}

	@DeleteMapping("/{id}")
	fun delete(@PathVariable id: String): ResponseEntity<Void> {
		if (!templates.existsById(id)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found")
		}
		templates.deleteById(id)
		return ResponseEntity.noContent().build()
	}

	private fun get(id: String): PromptTemplate =
		templates.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found") }
}
