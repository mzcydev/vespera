package com.vespera.control

import com.vespera.control.model.Message
import com.vespera.control.prompt.MessagePath
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant

class MessagePathTests {
	@Test
	fun `active path follows parent links of the newest message`() {
		val root = Message(id = "1", chatId = "c", role = "user", swipes = listOf("hi"), createdAt = Instant.ofEpochSecond(1))
		val alt = Message(id = "2", chatId = "c", parentId = "1", role = "assistant", swipes = listOf("alt"), createdAt = Instant.ofEpochSecond(2))
		val chosen = Message(id = "3", chatId = "c", parentId = "1", role = "assistant", swipes = listOf("chosen"), createdAt = Instant.ofEpochSecond(3))
		val after = Message(id = "4", chatId = "c", parentId = "3", role = "user", swipes = listOf("next"), createdAt = Instant.ofEpochSecond(4))

		val path = MessagePath.activePath(listOf(root, alt, chosen, after))

		assertEquals(listOf("1", "3", "4"), path.map { it.id })
	}

	@Test
	fun `pathTo returns only the branch above the leaf`() {
		val root = Message(id = "1", chatId = "c", role = "user", swipes = listOf("hi"))
		val alt = Message(id = "2", chatId = "c", parentId = "1", role = "assistant", swipes = listOf("alt"))
		val chosen = Message(id = "3", chatId = "c", parentId = "1", role = "assistant", swipes = listOf("chosen"))

		assertEquals(listOf("1", "2"), MessagePath.pathTo(listOf(root, chosen, alt), alt).map { it.id })
	}
}
