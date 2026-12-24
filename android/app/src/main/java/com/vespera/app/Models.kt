package com.vespera.app

data class AuthRequest(val username: String, val password: String, val code: String? = null)

data class AuthResponse(
    val token: String? = null,
    val tokenType: String? = null,
    val expiresAt: String? = null,
    val userId: String? = null,
    val username: String? = null,
    val twoFactorRequired: Boolean = false,
)

data class MeDto(val id: String? = null, val username: String? = null)

data class SessionDto(
    val id: String? = null,
    val device: String? = null,
    val ip: String? = null,
    val createdAt: String? = null,
    val lastSeenAt: String? = null,
    val current: Boolean = false,
)

data class TwoFactorStatusDto(val enabled: Boolean = false)

data class TwoFactorSetupDto(val secret: String? = null, val otpauthUrl: String? = null)

data class TwoFactorCodeRequest(val code: String)

data class TwoFactorEnableDto(val recoveryCodes: List<String>? = null)

enum class Tab(val label: String) {
    Discovery("Discover"),
    Search("Search"),
    Create("Create"),
    Chats("Chats"),
    Profile("Profile"),
}

data class CharacterDto(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val scenario: String? = null,
    val firstMessage: String? = null,
    val tags: List<String>? = null,
    val avatarUrl: String? = null,
    val preMemories: Map<String, String>? = null,
    val defaultAuthorNote: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

data class PersonaDto(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val appearance: String? = null,
    val backstory: String? = null,
    val isDefault: Boolean = false,
)

data class PersonaRequest(
    val name: String,
    val description: String = "",
    val appearance: String = "",
    val backstory: String = "",
    val isDefault: Boolean = false,
)

typealias CreatePersonaRequest = PersonaRequest

data class ChatDto(
    val id: String? = null,
    val characterId: String? = null,
    val personaId: String? = null,
    val title: String? = null,
    val authorNote: String? = null,
    val worldInfo: String? = null,
    val authorNoteDepth: Int? = null,
    val checkInEnabled: Boolean? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

data class CreateChatRequest(
    val characterId: String,
    val personaId: String,
    val title: String = "",
)

data class UpdateChatRequest(
    val title: String? = null,
    val authorNote: String? = null,
    val worldInfo: String? = null,
    val authorNoteDepth: Int? = null,
    val checkInEnabled: Boolean? = null,
    val checkInDelayHours: Int? = null,
)

data class MessageDto(
    val id: String? = null,
    val chatId: String? = null,
    val parentId: String? = null,
    val role: String? = null,
    val swipes: List<String>? = null,
    val activeSwipeIndex: Int? = null,
    val imageUrl: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
) {
    fun activeText(): String {
        val list = swipes ?: emptyList()
        if (list.isEmpty()) return ""
        val idx = (activeSwipeIndex ?: 0).coerceIn(0, list.size - 1)
        return list[idx]
    }
}

data class ReplyRequest(val content: String)

data class SelectSwipeRequest(val activeSwipeIndex: Int)

data class RegisterDeviceRequest(val token: String, val platform: String = "android")

data class PromptTemplateDto(
    val id: String? = null,
    val name: String? = null,
    val text: String? = null,
    val category: String? = null,
)

data class TemplateRequest(val name: String, val text: String, val category: String = "")

data class SearchResultDto(
    val chatId: String? = null,
    val chatTitle: String? = null,
    val characterId: String? = null,
    val characterName: String? = null,
    val messageId: String? = null,
    val role: String? = null,
    val snippet: String? = null,
    val createdAt: String? = null,
)

data class ShareLinkDto(val token: String? = null, val url: String? = null)

data class ImportCharacterRequest(val token: String)

data class NotificationDto(
    val id: String? = null,
    val chatId: String? = null,
    val characterId: String? = null,
    val title: String? = null,
    val body: String? = null,
    val read: Boolean? = null,
    val createdAt: String? = null,
)

data class DeltaDto(val text: String? = null)

data class ErrorDto(val message: String? = null)

/** Returns the messages on the active branch: start at the newest leaf and walk parents. */
fun activePath(all: List<MessageDto>): List<MessageDto> {
    if (all.isEmpty()) return emptyList()
    val byId = all.associateBy { it.id }
    val parentIds = all.mapNotNull { it.parentId }.toSet()
    var current: MessageDto? = all.lastOrNull { it.id != null && it.id !in parentIds } ?: all.last()
    val path = ArrayDeque<MessageDto>()
    val seen = mutableSetOf<String?>()
    while (current != null && seen.add(current.id)) {
        path.addFirst(current)
        current = current.parentId?.let { byId[it] }
    }
    return path.toList()
}
