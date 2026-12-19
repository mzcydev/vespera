package com.vespera.control.auth

import org.springframework.data.mongodb.repository.MongoRepository

interface UserRepository : MongoRepository<User, String> {
	fun findByUsername(username: String): User?
}
