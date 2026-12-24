package com.vespera.control.api

import com.vespera.control.model.Character
import com.vespera.control.model.CharacterImage
import com.vespera.control.model.Share
import com.vespera.control.repository.CharacterImageRepository
import com.vespera.control.repository.CharacterRepository
import com.vespera.control.repository.ShareRepository
import jakarta.validation.Valid
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

data class ShareLinkResponse(
	val token: String,
	val url: String,
)

data class SharedCharacterResponse(
	val token: String,
	val name: String,
	val description: String,
	val scenario: String,
	val firstMessage: String,
	val alternateGreetings: List<String>,
	val exampleDialogue: String,
	val tags: List<String>,
	val preMemories: Map<String, String>,
	val defaultAuthorNote: String,
	val avatarUrl: String?,
)

@RestController
class ShareController(
	private val characters: CharacterRepository,
	private val images: CharacterImageRepository,
	private val shares: ShareRepository,
) {
	/** Returns the existing share link for a character, or makes a new one. */
	@PostMapping("/api/v1/characters/{id}/share")
	fun create(@PathVariable id: String): ShareLinkResponse {
		val character = requireCharacter(id)
		val existing = shares.findByCharacterId(id).firstOrNull()
		val share = existing ?: shares.save(Share(id = UUID.randomUUID().toString(), characterId = id))
		return ShareLinkResponse(token = share.id, url = "https://vespera.mzcy.dev/app/?share=${share.id}")
	}

	@GetMapping("/api/v1/characters/{id}/share")
	fun getLink(@PathVariable id: String): ShareLinkResponse {
		requireCharacter(id)
		val share = shares.findByCharacterId(id).firstOrNull()
			?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Character is not shared")
		return ShareLinkResponse(token = share.id, url = "https://vespera.mzcy.dev/app/?share=${share.id}")
	}

	@DeleteMapping("/api/v1/characters/{id}/share")
	fun revoke(@PathVariable id: String): ResponseEntity<Void> {
		requireCharacter(id)
		shares.deleteByCharacterId(id)
		return ResponseEntity.noContent().build()
	}

	/** Public: read a shared character by token. No login needed. */
	@GetMapping("/api/v1/share/{token}")
	fun publicCharacter(@PathVariable token: String): SharedCharacterResponse {
		val character = sharedCharacter(token)
		val id = character.id ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
		val avatar = if (images.existsById(id)) "/api/v1/share/$token/image" else null
		return SharedCharacterResponse(
			token = token,
			name = character.name,
			description = character.description,
			scenario = character.scenario,
			firstMessage = character.firstMessage,
			alternateGreetings = character.alternateGreetings,
			exampleDialogue = character.exampleDialogue,
			tags = character.tags,
			preMemories = character.preMemories,
			defaultAuthorNote = character.defaultAuthorNote,
			avatarUrl = avatar,
		)
	}

	/** Public: avatar image for a shared character. */
	@GetMapping("/api/v1/share/{token}/image")
	fun publicImage(@PathVariable token: String): ResponseEntity<ByteArray> {
		val character = sharedCharacter(token)
		val stored = images.findById(character.id ?: "")
			.orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Character image not found") }
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(stored.contentType))
			.cacheControl(CacheControl.noStore())
			.body(stored.data)
	}

	/** Logged in: copy a shared character into this account. */
	@PostMapping("/api/v1/characters/import")
	fun importCharacter(@Valid @RequestBody req: ImportCharacterRequest): ResponseEntity<Character> {
		val shared = sharedCharacter(req.token.trim())
		val sourceId = shared.id ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
		val copy = characters.save(
			Character(
				name = shared.name,
				description = shared.description,
				scenario = shared.scenario,
				firstMessage = shared.firstMessage,
				alternateGreetings = shared.alternateGreetings,
				exampleDialogue = shared.exampleDialogue,
				tags = shared.tags,
				preMemories = shared.preMemories,
				defaultAuthorNote = shared.defaultAuthorNote,
			)
		)
		val newId = copy.id ?: throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Character has no id")
		val stored = images.findById(sourceId).orElse(null)
		val result = if (stored != null) {
			images.save(CharacterImage(characterId = newId, contentType = stored.contentType, data = stored.data))
			characters.save(copy.copy(avatarUrl = "/api/v1/characters/$newId/image"))
		} else {
			copy
		}
		return ResponseEntity.status(HttpStatus.CREATED).body(result)
	}

	private fun requireCharacter(id: String): Character =
		characters.findById(id).orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found") }

	private fun sharedCharacter(token: String): Character {
		val share = shares.findById(token).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Share link not found")
		}
		return characters.findById(share.characterId).orElseThrow {
			ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found")
		}
	}
}

data class ImportCharacterRequest(
	@field:jakarta.validation.constraints.NotBlank val token: String,
)
