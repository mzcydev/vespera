package com.vespera.control.api

import org.redisson.api.RedissonClient
import org.springframework.data.mongodb.core.MongoTemplate
import org.bson.Document
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Duration

data class HealthResponse(
	val status: String,
	val mongo: Boolean,
	val redis: Boolean,
)

@RestController
@RequestMapping("/api/v1/health")
class HealthController(
	private val mongoTemplate: MongoTemplate,
	private val redissonClient: RedissonClient,
) {
	@GetMapping
	fun health(): HealthResponse {
		val mongo = runCatching {
			mongoTemplate.executeCommand(Document("ping", 1))
			true
		}.getOrDefault(false)

		val redis = runCatching {
			val bucket = redissonClient.getBucket<String>("vespera:health:ping")
			bucket.set("ok", Duration.ofSeconds(10))
			bucket.get() == "ok"
		}.getOrDefault(false)

		val status = if (mongo && redis) "UP" else "DOWN"
		return HealthResponse(status = status, mongo = mongo, redis = redis)
	}
}
