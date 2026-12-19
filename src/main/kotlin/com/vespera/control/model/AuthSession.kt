package com.vespera.control.model

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

/** One logged-in device. The id is also the "sid" claim inside the login token. */
@Document(collection = "auth_sessions")
data class AuthSession(
	@Id val id: String,
	val username: String,
	val device: String,
	val userAgent: String? = null,
	val ip: String? = null,
	val createdAt: Instant = Instant.now(),
	val lastSeenAt: Instant = Instant.now(),
)
