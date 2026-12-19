package com.vespera.control.api

import com.vespera.control.model.Chat
import com.vespera.control.repository.ChatRepository
import com.vespera.control.summary.SummaryService
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/v1/chats")
class SummaryController(
	private val summaryService: SummaryService,
	private val chats: ChatRepository,
) {
	/** Runs a rolling summary now instead of waiting for the background job. */
	@PostMapping("/{chatId}/summarize")
	fun summarize(@PathVariable chatId: String): Chat {
		if (!chats.existsById(chatId)) {
			throw ResponseStatusException(HttpStatus.NOT_FOUND, "Chat not found")
		}
		return summaryService.summarize(chatId, force = true)
			?: throw ResponseStatusException(HttpStatus.CONFLICT, "Chat is busy, try again")
	}
}
