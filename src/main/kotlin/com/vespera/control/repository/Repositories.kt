package com.vespera.control.repository

import com.vespera.control.model.AuthSession
import com.vespera.control.model.Character
import com.vespera.control.model.CharacterImage
import com.vespera.control.model.Chat
import com.vespera.control.model.DeviceToken
import com.vespera.control.model.Lorebook
import com.vespera.control.model.Message
import com.vespera.control.model.MessageImage
import com.vespera.control.model.Notification
import com.vespera.control.model.Persona
import com.vespera.control.model.PromptTemplate
import com.vespera.control.model.Share
import org.springframework.data.mongodb.repository.MongoRepository
import java.util.Optional

interface AuthSessionRepository : MongoRepository<AuthSession, String> {
	fun findByUsernameOrderByLastSeenAtDesc(username: String): List<AuthSession>
	fun deleteByUsername(username: String)
}

interface CharacterRepository : MongoRepository<Character, String>
interface PersonaRepository : MongoRepository<Persona, String>
interface CharacterImageRepository : MongoRepository<CharacterImage, String>
interface MessageImageRepository : MongoRepository<MessageImage, String>

interface DeviceTokenRepository : MongoRepository<DeviceToken, String> {
	fun findByToken(token: String): DeviceToken?
	fun deleteByToken(token: String)
}

interface ChatRepository : MongoRepository<Chat, String> {
	fun findByCharacterId(characterId: String): List<Chat>
}

interface NotificationRepository : MongoRepository<Notification, String> {
	fun findByReadFalseOrderByCreatedAtDesc(): List<Notification>
	fun deleteByChatId(chatId: String)
}

interface LorebookRepository : MongoRepository<Lorebook, String> {
	fun findByCharacterId(characterId: String): List<Lorebook>
	fun findByCharacterIdIsNull(): List<Lorebook>
}

interface ShareRepository : MongoRepository<Share, String> {
	fun findByCharacterId(characterId: String): List<Share>
	fun deleteByCharacterId(characterId: String)
}

interface PromptTemplateRepository : MongoRepository<PromptTemplate, String>

interface MessageRepository : MongoRepository<Message, String> {
	fun findByChatIdOrderByCreatedAtAsc(chatId: String): List<Message>
	fun deleteByChatId(chatId: String)
	fun findByIdAndChatId(id: String, chatId: String): Optional<Message>
}
