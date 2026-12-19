package com.vespera.control.summary

import org.redisson.api.RDelayedQueue
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

@Component
class SummaryScheduler(
	@Qualifier("summaryDelayedQueue") private val delayedQueue: RDelayedQueue<String>,
	@Value("\${vespera.memory.summary-every}") val summaryEvery: Int,
	@Value("\${vespera.memory.summary-delay-seconds}") private val delaySeconds: Long,
) {
	/** Queues a background summary when enough new messages have piled up. */
	fun scheduleIfNeeded(chatId: String, totalMessages: Int, summarizedMessages: Int) {
		if (totalMessages - summarizedMessages >= summaryEvery) {
			delayedQueue.offer(chatId, delaySeconds, TimeUnit.SECONDS)
		}
	}
}
