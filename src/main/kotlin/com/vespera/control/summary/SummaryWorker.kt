package com.vespera.control.summary

import jakarta.annotation.PreDestroy
import org.redisson.api.RBlockingQueue
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.util.concurrent.Executors

@Component
class SummaryWorker(
	@Qualifier("summaryQueue") private val summaryQueue: RBlockingQueue<String>,
	private val summaryService: SummaryService,
) {
	private val log = LoggerFactory.getLogger(javaClass)
	private val executor = Executors.newSingleThreadExecutor { r ->
		Thread(r, "vespera-summary-worker").apply { isDaemon = true }
	}
	@Volatile
	private var running = false

	@EventListener(ApplicationReadyEvent::class)
	fun start() {
		running = true
		executor.submit {
			while (running) {
				try {
					val chatId = summaryQueue.take()
					summaryService.summarize(chatId, force = false)
				} catch (e: InterruptedException) {
					Thread.currentThread().interrupt()
					break
				} catch (e: Exception) {
					log.error("Summary job failed: {}", e.message, e)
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
