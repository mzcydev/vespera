package com.vespera.control.api

import com.vespera.control.model.Character
import com.vespera.control.model.CharacterImage
import com.vespera.control.repository.CharacterImageRepository
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.ShareRepository
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.ObjectMapper
import java.time.Instant

@RestController
@RequestMapping("/api/v1/characters")
class CharacterController(
	private val characters: CharacterRepository,
	private val images: CharacterImageRepository,
	private val shares: ShareRepository,
	private val mapper: ObjectMapper,
) {

	@GetMapping
	fun list(): List<Character> = characters.findAll()

	@GetMapping("/{id}")
	fun get(@PathVariable id: String): Character =
		characters.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found") }

	/** Full JSON create. Use the multipart variant to add an image in the same call. */
	@PostMapping
	fun create(@Valid @RequestBody req: CharacterRequest): ResponseEntity<Character> {
		val created = characters.save(req.toModel())
		return ResponseEntity.status(HttpStatus.CREATED).body(created)
	}

	/** Simple create: name, first message, image, and optional pre-memory. */
	@PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
	fun createWithImage(
		@RequestParam name: String,
		@RequestParam firstMessage: String,
		@RequestParam(required = false) image: MultipartFile?,
		@RequestParam(required = false) preMemories: String?,
		@RequestParam(required = false) description: String?,
	): ResponseEntity<Character> {
		if (name.isBlank()) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "name must not be blank")
		}
		if (firstMessage.isBlank()) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "firstMessage must not be blank")
		}
		val memories = parsePreMemories(preMemories)
		val saved = characters.save(
			Character(
				name = name.trim(),
				description = description ?: "",
				firstMessage = firstMessage,
				preMemories = memories,
			)
		)
		if (image != null && !image.isEmpty) {
			val updated = saveImage(saved, image)
			return ResponseEntity.status(HttpStatus.CREATED).body(updated)
		}
		return ResponseEntity.status(HttpStatus.CREATED).body(saved)
	}

	@PutMapping("/{id}")
	fun update(@PathVariable id: String, @Valid @RequestBody req: CharacterRequest): Character {
		val existing = get(id)
		val avatar = req.avatarUrl ?: if (images.existsById(id)) existing.avatarUrl else null
		val updated = req.toModel().copy(id = existing.id, createdAt = existing.createdAt, avatarUrl = avatar)
		return characters.save(updated)
	}

	@PutMapping("/{id}/image", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
	fun uploadImage(@PathVariable id: String, @RequestParam image: MultipartFile): Character =
		saveImage(get(id), image)

	@GetMapping("/{id}/image")
	fun getImage(@PathVariable id: String): ResponseEntity<ByteArray> {
		val stored = images.findById(id).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Character image not found")
		}
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(stored.contentType))
			.body(stored.data)
	}

	@DeleteMapping("/{id}")
	fun delete(@PathVariable id: String): ResponseEntity<Void> {
		if (!characters.existsById(id)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
		}
		characters.deleteById(id)
		images.deleteById(id)
		shares.deleteByCharacterId(id)
		return ResponseEntity.noContent().build()
	}

	private fun saveImage(character: Character, file: MultipartFile): Character {
		val id = character.id ?: throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Character has no id")
		if (file.isEmpty) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "image is empty")
		}
		val contentType = detectImageType(file)
			?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "image must be PNG, JPEG or WebP")
		images.save(CharacterImage(characterId = id, contentType = contentType, data = file.bytes))
		val avatarUrl = "/api/v1/characters/$id/image"
		return if (character.avatarUrl == avatarUrl) character else characters.save(character.copy(avatarUrl = avatarUrl))
	}

	private fun detectImageType(file: MultipartFile): String? {
		val declared = file.contentType?.lowercase()?.substringBefore(';')?.trim()
		if (declared in ALLOWED_IMAGE_TYPES) return declared
		val ext = file.originalFilename?.substringAfterLast('.', "")?.lowercase()
		return when (ext) {
			"png" -> "image/png"
			"jpg", "jpeg" -> "image/jpeg"
			"webp" -> "image/webp"
			else -> null
		}
	}

	private fun parsePreMemories(raw: String?): Map<String, String> {
		if (raw.isNullOrBlank()) return emptyMap()
		val parsed = try {
			mapper.readValue(raw, Map::class.java)
		} catch (e: Exception) {
			throw ResponseStatusException(HttpStatus.BAD_REQUEST, "preMemories must be a JSON object of text values")
		}
		return parsed.entries
			.filter { it.value != null && it.value.toString().isNotBlank() }
			.associate { it.key.toString() to it.value.toString() }
	}

	private fun CharacterRequest.toModel() = Character(
		name = name,
		description = description,
		scenario = scenario,
		firstMessage = firstMessage,
		alternateGreetings = alternateGreetings,
		exampleDialogue = exampleDialogue,
		tags = tags,
		avatarUrl = avatarUrl,
		preMemories = preMemories,
		defaultAuthorNote = defaultAuthorNote,
	)

	companion object {
		val ALLOWED_IMAGE_TYPES = setOf("image/png", "image/jpeg", "image/webp")
	}
}
