package com.vespera.control.api

import com.vespera.control.model.Message
import com.vespera.control.reply.ReplyService
import jakarta.validation.Valid
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.Executor

@RestController
@RequestMapping("/api/v1")
class ReplyController(
	private val replyService: ReplyService,
	private val replyExecutor: Executor,
	private val mapper: ObjectMapper,
) {
	@PostMapping("/chats/{chatId}/reply", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
	fun reply(@PathVariable chatId: String, @Valid @RequestBody req: ReplyRequest): SseEmitter {
		replyService.requireChat(chatId)
		return stream { onDelta -> replyService.streamReply(chatId, req.content, onDelta) }
	}

	@PostMapping("/messages/{messageId}/swipes", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
	fun swipe(@PathVariable messageId: String): SseEmitter {
		replyService.requireAssistantMessage(messageId)
		return stream { onDelta -> replyService.streamSwipe(messageId, onDelta) }
	}

	private fun stream(generate: ((String) -> Unit) -> Message): SseEmitter {
		// Long enough for a RunPod cold start (240 s) plus inference.
		val emitter = SseEmitter(300_000L)
		replyExecutor.execute {
			try {
				val saved = generate { delta ->
					emitter.send(SseEmitter.event().name("delta").data(mapper.writeValueAsString(mapOf("text" to delta))))
				}
				emitter.send(SseEmitter.event().name("done").data(mapper.writeValueAsString(saved)))
				emitter.complete()
			} catch (e: Exception) {
				runCatching {
					emitter.send(
						SseEmitter.event().name("error")
							.data(mapper.writeValueAsString(mapOf("message" to (e.message ?: "Reply failed"))))
					)
				}
				emitter.complete()
			}
		}
		return emitter
	}
}
