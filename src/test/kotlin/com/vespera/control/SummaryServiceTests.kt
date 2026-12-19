package com.vespera.control

import com.vespera.control.model.Chat
import com.vespera.control.model.Message
import com.vespera.control.repository.ChatRepository
import com.vespera.control.repository.MessageRepository
import com.vespera.control.summary.SummaryService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest
class SummaryServiceTests {

	@Autowired
	lateinit var summaryService: SummaryService

	@Autowired
	lateinit var chats: ChatRepository

	@Autowired
	lateinit var messages: MessageRepository

	@Test
	fun `manual summary updates rolling summary and message count`() {
		val chat = chats.save(Chat(characterId = "c1", personaId = "p1", title = "Summary test"))
		try {
			repeat(3) { i ->
				messages.save(Message(chatId = chat.id!!, role = "user", swipes = listOf("line $i")))
				messages.save(Message(chatId = chat.id!!, role = "assistant", swipes = listOf("reply $i")))
			}

			val updated = summaryService.summarize(chat.id!!, force = true)

			assertNotNull(updated)
			assertEquals("Stub summary of the story so far.", updated!!.rollingSummary)
			assertEquals(6, updated.summarizedMessageCount)
		} finally {
			messages.deleteByChatId(chat.id!!)
			chats.deleteById(chat.id!!)
		}
	}
}
