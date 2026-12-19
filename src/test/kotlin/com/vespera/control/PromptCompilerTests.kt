package com.vespera.control

import com.vespera.control.model.Character
import com.vespera.control.model.Chat
import com.vespera.control.model.LoreEntry
import com.vespera.control.model.Lorebook
import com.vespera.control.model.Message
import com.vespera.control.model.Persona
import com.vespera.control.prompt.PromptCompiler
import com.vespera.control.repository.LorebookRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest
class PromptCompilerTests {

	@Autowired
	lateinit var compiler: PromptCompiler

	@Autowired
	lateinit var lorebookRepository: LorebookRepository

	@Test
	fun `builds system prompt and puts author note at depth`() {
		val character = Character(
			name = "Mira",
			description = "Neon Lounge bartender",
			scenario = "Late night at the bar",
			defaultAuthorNote = "Keep replies short.",
		)
		val persona = Persona(name = "Alex", backstory = "A traveler")
		val chat = Chat(
			characterId = "c1",
			personaId = "p1",
			pinnedMemories = listOf("Mira wears a silver ring"),
			rollingSummary = "Alex walked into the bar",
		)
		val history = listOf(
			Message(chatId = "chat1", role = "user", swipes = listOf("Hi")),
			Message(chatId = "chat1", role = "assistant", swipes = listOf("Welcome")),
			Message(chatId = "chat1", role = "user", swipes = listOf("One drink")),
		)

		val prompt = compiler.compile(chat, character, persona, history)

		assertEquals("system", prompt[0].role)
		val system = prompt[0].content
		assertTrue(system.contains("Mira"))
		assertTrue(system.contains("Neon Lounge bartender"))
		assertTrue(system.contains("Late night at the bar"))
		assertTrue(system.contains("Alex"))
		assertTrue(system.contains("A traveler"))
		assertTrue(system.contains("Mira wears a silver ring"))
		assertTrue(system.contains("Alex walked into the bar"))

		// Author note is inserted 2 messages before the end: [system, Hi, author note, Welcome, One drink]
		assertEquals("Hi", prompt[1].content)
		assertTrue(prompt[2].content.contains("Author's note"))
		assertTrue(prompt[2].content.contains("Keep replies short."))
		assertFalse(prompt[3].content.contains("Author's note"))
		assertEquals("Welcome", prompt[3].content)
		assertEquals("One drink", prompt[4].content)
	}

	@Test
	fun `caps history window at 25 messages`() {
		val chat = Chat(characterId = "c2", personaId = "p2")
		val history = (1..40).map { Message(chatId = "chat2", role = "user", swipes = listOf("m$it")) }

		val prompt = compiler.compile(chat, Character(name = "Mira"), Persona(name = "Alex"), history)

		assertEquals(26, prompt.size)
		assertEquals("m16", prompt[1].content)
		assertEquals("m40", prompt.last().content)
	}

	@Test
	fun `includes pre-memory and lets a chat author note replace the character default`() {
		val character = Character(
			name = "Mira",
			preMemories = mapOf("likes" to "rain", "dislikes" to "loud noise"),
			defaultAuthorNote = "Character note",
		)
		val chat = Chat(
			id = "chat-note",
			characterId = "c4",
			personaId = "p4",
			authorNote = "Chat note",
			authorNoteDepth = 1,
		)
		val history = listOf(
			Message(chatId = "chat-note", role = "user", swipes = listOf("u1")),
			Message(chatId = "chat-note", role = "assistant", swipes = listOf("a1")),
			Message(chatId = "chat-note", role = "user", swipes = listOf("u2")),
		)

		val prompt = compiler.compile(chat, character, Persona(name = "Alex"), history)

		val system = prompt[0].content
		assertTrue(system.contains("likes: rain"))
		assertTrue(system.contains("dislikes: loud noise"))
		// Depth 1: [system, u1, a1, author note, u2]
		assertEquals(5, prompt.size)
		assertTrue(prompt[3].content.contains("Chat note"))
		assertFalse(prompt.any { it.content.contains("Character note") })
	}

	@Test
	fun `injects matched lore entries recursively and skips unmatched ones`() {
		val book = lorebookRepository.save(
			Lorebook(
				name = "Bar lore",
				entries = listOf(
					LoreEntry(keys = emptyList(), content = "The city is called Vespera.", constant = true),
					LoreEntry(keys = listOf("silver ring"), content = "The silver ring is a key to the vault."),
					LoreEntry(keys = listOf("vault"), content = "The vault is under the bar."),
					LoreEntry(keys = listOf("dragon"), content = "The dragon sleeps in the hills."),
				),
			)
		)
		try {
			val chat = Chat(characterId = "c3", personaId = "p3")
			val character = Character(name = "Mira")
			val persona = Persona(name = "Alex")

			val matchedPrompt = compiler.compile(
				chat, character, persona,
				listOf(Message(chatId = "chat3", role = "user", swipes = listOf("I like your silver ring."))),
			)
			val system = matchedPrompt[0].content
			assertTrue(system.contains("The city is called Vespera."))
			assertTrue(system.contains("The silver ring is a key to the vault."))
			assertTrue(system.contains("The vault is under the bar."), "vault entry should be reached on the second pass")
			assertFalse(system.contains("The dragon sleeps in the hills."))

			val plainPrompt = compiler.compile(
				chat, character, persona,
				listOf(Message(chatId = "chat3", role = "user", swipes = listOf("Hello there."))),
			)
			val plainSystem = plainPrompt[0].content
			assertTrue(plainSystem.contains("The city is called Vespera."))
			assertFalse(plainSystem.contains("silver ring"))
			assertFalse(plainSystem.contains("vault"))
		} finally {
			lorebookRepository.deleteById(book.id!!)
		}
	}
}
