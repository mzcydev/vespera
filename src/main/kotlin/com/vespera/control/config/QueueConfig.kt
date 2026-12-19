package com.vespera.control.config

import org.redisson.api.RBlockingQueue
import org.redisson.api.RDelayedQueue
import org.redisson.api.RedissonClient
import org.redisson.client.codec.StringCodec
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class QueueConfig {
	@Bean
	fun summaryQueue(redisson: RedissonClient): RBlockingQueue<String> =
		redisson.getBlockingQueue("vespera:queue:summarize", StringCodec.INSTANCE)

	@Bean(destroyMethod = "destroy")
	fun summaryDelayedQueue(
		redisson: RedissonClient,
		@Qualifier("summaryQueue") summaryQueue: RBlockingQueue<String>,
	): RDelayedQueue<String> = redisson.getDelayedQueue(summaryQueue)

	@Bean
	fun checkInQueue(redisson: RedissonClient): RBlockingQueue<String> =
		redisson.getBlockingQueue("vespera:queue:checkin", StringCodec.INSTANCE)

	@Bean(destroyMethod = "destroy")
	fun checkInDelayedQueue(
		redisson: RedissonClient,
		@Qualifier("checkInQueue") checkInQueue: RBlockingQueue<String>,
	): RDelayedQueue<String> = redisson.getDelayedQueue(checkInQueue)
}
