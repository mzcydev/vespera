package com.vespera.control.checkin

import jakarta.annotation.PreDestroy
import org.redisson.api.RBlockingQueue
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.util.concurrent.Executors

@Component
class CheckInWorker(
	@Qualifier("checkInQueue") private val checkInQueue: RBlockingQueue<String>,
	private val checkInService: CheckInService,
) {
	private val log = LoggerFactory.getLogger(javaClass)
	private val executor = Executors.newSingleThreadExecutor { r ->
		Thread(r, "vespera-checkin-worker").apply { isDaemon = true }
	}
	@Volatile
	private var running = false

	@EventListener(ApplicationReadyEvent::class)
	fun start() {
		running = true
		executor.submit {
			while (running) {
				try {
					val chatId = checkInQueue.take()
					checkInService.process(chatId)
				} catch (e: InterruptedException) {
					Thread.currentThread().interrupt()
					break
				} catch (e: Exception) {
					log.error("Check-in job failed: {}", e.message, e)
				}
			}
		}
	}

	@PreDestroy
	fun stop() {
		running = false
		executor.shutdownNow()
	}
}
