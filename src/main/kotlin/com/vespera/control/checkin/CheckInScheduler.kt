package com.vespera.control.checkin

import org.redisson.api.RDelayedQueue
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

@Component
class CheckInScheduler(
	@Qualifier("checkInDelayedQueue") private val delayedQueue: RDelayedQueue<String>,
	/** Test/dev override: when > 0, use seconds instead of hours. */
	@Value("\${vespera.checkin.test-delay-seconds:0}") private val testDelaySeconds: Long,
) {
	/** Schedules one check-in job for a chat after its idle delay. */
	fun schedule(chatId: String, delayHours: Int) {
		if (testDelaySeconds > 0) {
			delayedQueue.offer(chatId, testDelaySeconds, TimeUnit.SECONDS)
		} else {
			delayedQueue.offer(chatId, delayHours.toLong(), TimeUnit.HOURS)
		}
	}
}
