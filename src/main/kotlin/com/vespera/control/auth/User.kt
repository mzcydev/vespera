package com.vespera.control.auth

import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.time.Instant

@Document(collection = "users")
data class User(
	@Id val id: String? = null,
	@Indexed(unique = true) val username: String,
	val passwordHash: String,
	val createdAt: Instant = Instant.now(),
	val totpSecret: String? = null,
	val totpEnabled: Boolean = false,
	val totpPendingSecret: String? = null,
	val recoveryCodeHashes: List<String> = emptyList(),
	/** Premium users keep old chats longer than 30 days. */
	val premium: Boolean = false,
)
