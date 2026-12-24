package com.vespera.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vespera.app.ApiClient
import com.vespera.app.CharacterDto
import com.vespera.app.ChatDto
import com.vespera.app.SearchResultDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SearchScreen(
    onOpenCharacter: (CharacterDto) -> Unit,
    onOpenChat: (CharacterDto, ChatDto) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var characters by remember { mutableStateOf<List<CharacterDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var messageResults by remember { mutableStateOf<List<SearchResultDto>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            characters = withContext(Dispatchers.IO) { ApiClient.api().characters() }
        } catch (t: Throwable) {
            error = ApiClient.errorMessage(t)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            messageResults = emptyList()
            searching = false
            searchError = null
            return@LaunchedEffect
        }
        delay(300)
        searching = true
        searchError = null
        try {
            messageResults = withContext(Dispatchers.IO) { ApiClient.api().search(q) }
        } catch (t: Throwable) {
            searchError = ApiClient.errorMessage(t)
            messageResults = emptyList()
        } finally {
            searching = false
        }
    }

    val filtered = remember(query, characters) {
        val q = query.trim()
        if (q.isEmpty()) {
            characters
        } else {
            characters.filter { c ->
                val fields = listOfNotNull(c.name, c.description, c.firstMessage, c.scenario) +
                    (c.tags ?: emptyList())
                fields.any { it.contains(q, ignoreCase = true) }
            }
        }
    }

    fun openResult(result: SearchResultDto) {
        val chatId = result.chatId ?: return
        scope.launch {
            try {
                val pair = withContext(Dispatchers.IO) {
                    val api = ApiClient.api()
                    val chat = api.chat(chatId)
                    val character = characters.find { it.id == result.characterId }
                        ?: api.characters().find { it.id == result.characterId }
                        ?: CharacterDto(id = result.characterId, name = result.characterName)
                    character to chat
                }
                onOpenChat(pair.first, pair.second)
            } catch (t: Throwable) {
                searchError = ApiClient.errorMessage(t)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(title = "Search", subtitle = "Find a character or a chat message")
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search characters and messages") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { reloadKey++ }) { Text("Retry") }
                }
                characters.isEmpty() && query.isBlank() -> EmptyHint(
                    title = "Nothing to search yet",
                    message = "Create a character first.",
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (filtered.isNotEmpty()) {
                        item(key = "characters-head") {
                            Text(
                                text = "Characters",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        items(items = filtered, key = { "c-${it.id ?: it.hashCode()}" }) { character ->
                            CharacterCard(
                                character = character,
                                onClick = { onOpenCharacter(character) },
                            )
                        }
                    } else if (query.isNotBlank()) {
                        item(key = "no-characters") {
                            Text(
                                text = "No characters match \"${query.trim()}\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (query.isNotBlank()) {
                        item(key = "messages-head") {
                            Text(
                                text = "Chat messages",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        if (searching) {
                            item(key = "messages-loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    contentAlignment = Alignment.Center,
                                ) { CircularProgressIndicator() }
                            }
                        } else if (searchError != null) {
                            item(key = "messages-error") {
                                Text(
                                    text = searchError ?: "",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        } else if (messageResults.isEmpty()) {
                            item(key = "messages-empty") {
                                Text(
                                    text = "No messages match \"${query.trim()}\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Start,
                                )
                            }
                        } else {
                            items(
                                items = messageResults,
                                key = { "m-${it.messageId ?: it.hashCode()}" },
                            ) { result ->
                                MessageResultCard(result = result, onClick = { openResult(result) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageResultCard(result: SearchResultDto, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = formatText(result.characterName ?: "Character"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = (result.role ?: "message").let { if (it == "user") "You" else it },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = formatText(result.snippet ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
            )
        }
    }
}
