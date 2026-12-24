package com.vespera.app.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vespera.app.ApiClient
import com.vespera.app.CharacterDto
import com.vespera.app.ChatDto
import com.vespera.app.CreateChatRequest
import com.vespera.app.CreatePersonaRequest
import com.vespera.app.ImportCharacterRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    character: CharacterDto,
    onBack: () -> Unit,
    onOpenChat: (ChatDto) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var chats by remember { mutableStateOf<List<ChatDto>>(emptyList()) }
    var personaId by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ChatDto?>(null) }
    var confirmDeleteCharacter by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    var importLink by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var importBusy by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            val characterId = character.id
            if (characterId == null) {
                error = "Character has no id."
                return@LaunchedEffect
            }
            val result = withContext(Dispatchers.IO) {
                val api = ApiClient.api()
                var personas = api.personas()
                if (personas.isEmpty()) {
                    personas = listOf(api.createPersona(CreatePersonaRequest("User")))
                }
                val list = api.chats(characterId)
                list.sortedByDescending { it.updatedAt ?: it.createdAt ?: "" } to (personas.firstOrNull { it.isDefault } ?: personas.first()).id
            }
            chats = result.first
            personaId = result.second
        } catch (t: Throwable) {
            error = ApiClient.errorMessage(t)
        } finally {
            loading = false
        }
    }

    fun startChat() {
        val characterId = character.id ?: return
        val pid = personaId ?: return
        if (creating) return
        creating = true
        error = null
        scope.launch {
            try {
                val chat = withContext(Dispatchers.IO) {
                    ApiClient.api().createChat(CreateChatRequest(characterId = characterId, personaId = pid))
                }
                onOpenChat(chat)
            } catch (t: Throwable) {
                error = ApiClient.errorMessage(t)
            } finally {
                creating = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VesperaBackgroundBrush),
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Text(
                            text = formatText(character.name ?: "Character"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            val id = character.id ?: return@IconButton
                            scope.launch {
                                try {
                                    val link = withContext(Dispatchers.IO) { ApiClient.api().shareCharacter(id) }
                                    val url = link.url ?: "https://vespera.mzcy.dev/app/?share=${link.token ?: ""}"
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, url)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share character"))
                                } catch (t: Throwable) {
                                    error = ApiClient.errorMessage(t)
                                }
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share character",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        IconButton(onClick = { confirmDeleteCharacter = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete character",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val imagePath = character.avatarUrl
                        if (!imagePath.isNullOrBlank()) {
                            AuthImage(
                                path = imagePath,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(20.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = (character.name ?: "?").take(1).uppercase(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatText(character.name ?: "Unnamed"),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val sub = character.description?.takeIf { it.isNotBlank() }
                            if (sub != null) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = formatText(sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { startChat() },
                    enabled = !creating && personaId != null,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(52.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (creating) "Starting..." else "Start new chat")
                }

                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        importLink = ""
                        importError = null
                        importOpen = true
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text("Import from share link")
                }

                if (error != null) {
                    Text(
                        text = error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        chats.isEmpty() -> EmptyHint(
                            title = "No chats yet",
                            message = "Tap Start new chat to begin.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(items = chats, key = { it.id ?: it.hashCode() }) { chat ->
                                ChatRow(
                                    chat = chat,
                                    fallbackTitle = character.name ?: "Chat",
                                    onClick = { onOpenChat(chat) },
                                    onDelete = { pendingDelete = chat },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteCharacter) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCharacter = false },
            title = { Text("Delete character?") },
            text = { Text("This removes ${character.name ?: "the character"} and its image. Chats stay on the server until removed.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteCharacter = false
                    scope.launch {
                        try {
                            val id = character.id ?: return@launch
                            withContext(Dispatchers.IO) { ApiClient.api().deleteCharacter(id) }
                            onBack()
                        } catch (t: Throwable) {
                            error = ApiClient.errorMessage(t)
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteCharacter = false }) { Text("Cancel") }
            },
        )
    }

    if (importOpen) {
        AlertDialog(
            onDismissRequest = { if (!importBusy) importOpen = false },
            title = { Text("Import character") },
            text = {
                Column {
                    Text(
                        text = "Paste a Vespera share link or token.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = importLink,
                        onValueChange = { importLink = it },
                        label = { Text("Share link") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (importError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = importError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !importBusy, onClick = {
                    val raw = importLink.trim()
                    val token = if (raw.contains("share=")) raw.substringAfter("share=").substringBefore("&").substringBefore("#") else raw
                    if (token.isBlank()) {
                        importError = "Paste a share link or token."
                        return@TextButton
                    }
                    importBusy = true
                    importError = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                ApiClient.api().importCharacter(ImportCharacterRequest(token))
                            }
                            importBusy = false
                            importOpen = false
                            reloadKey++
                        } catch (t: Throwable) {
                            importBusy = false
                            importError = ApiClient.errorMessage(t)
                        }
                    }
                }) { Text(if (importBusy) "Importing..." else "Import") }
            },
            dismissButton = {
                TextButton(enabled = !importBusy, onClick = { importOpen = false }) { Text("Cancel") }
            },
        )
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete chat?") },
            text = { Text("This removes the chat and all its messages.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { ApiClient.api().deleteChat(toDelete.id ?: return@withContext) }
                            reloadKey++
                        } catch (t: Throwable) {
                            error = ApiClient.errorMessage(t)
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatRow(
    chat: ChatDto,
    fallbackTitle: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatText(chat.title?.takeIf { it.isNotBlank() } ?: fallbackTitle),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val note = chat.authorNote?.takeIf { it.isNotBlank() }
                Text(
                    text = formatText(note ?: "Tap to open"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete chat",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
