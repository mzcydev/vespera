package com.vespera.control.config

import org.redisson.Redisson
import org.redisson.api.RedissonClient
import org.redisson.config.Config
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class RedissonConfig(
	@Value("\${vespera.redis.host}") private val host: String,
	@Value("\${vespera.redis.port}") private val port: Int,
) {
	@Bean(destroyMethod = "shutdown")
	fun redissonClient(): RedissonClient {
		val config = Config().apply {
			useSingleServer()
				.setAddress("redis://$host:$port")
		}
		return Redisson.create(config)
	}
}
