package com.vespera.app.ui

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.vespera.app.ApiClient
import com.vespera.app.ChatDto
import com.vespera.app.MessageDto
import com.vespera.app.PromptTemplateDto
import com.vespera.app.UpdateChatRequest
import com.vespera.app.activePath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chatId: String,
    title: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val listState = rememberLazyListState()

    var chat by remember { mutableStateOf<ChatDto?>(null) }
    var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var streaming by remember { mutableStateOf<String?>(null) }
    var pendingUser by remember { mutableStateOf<String?>(null) }
    var showNote by remember { mutableStateOf(false) }
    var noteDraft by remember { mutableStateOf("") }
    var worldDraft by remember { mutableStateOf("") }
    var templates by remember { mutableStateOf<List<PromptTemplateDto>>(emptyList()) }
    var generatingImage by remember { mutableStateOf<String?>(null) }

    val busy = pendingUser != null || streaming != null

    suspend fun loadAll() {
        try {
            val result = withContext(Dispatchers.IO) {
                val api = ApiClient.api()
                val c = api.chat(chatId)
                val m = api.messages(chatId)
                c to m
            }
            chat = result.first
            messages = result.second
            error = null
        } catch (t: Throwable) {
            error = ApiClient.errorMessage(t)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(chatId) {
        loadAll()
    }

    fun send() {
        val text = input.trim()
        if (text.isBlank() || busy) return
        input = ""
        error = null
        streaming = ""
        pendingUser = text
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ApiClient.reply(chatId, text) { delta ->
                        mainHandler.post { streaming = (streaming ?: "") + delta }
                    }
                }
                val fresh = withContext(Dispatchers.IO) { ApiClient.api().messages(chatId) }
                messages = fresh
            } catch (t: Throwable) {
                error = ApiClient.errorMessage(t)
                runCatching {
                    val fresh = withContext(Dispatchers.IO) { ApiClient.api().messages(chatId) }
                    messages = fresh
                }
            } finally {
                streaming = null
                pendingUser = null
            }
        }
    }

    fun imagine(messageId: String) {
        if (generatingImage != null || busy) return
        error = null
        generatingImage = messageId
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    ApiClient.api().generateMessageImage(messageId)
                }
                messages = messages.map { if (it.id == updated.id) updated else it }
            } catch (t: Throwable) {
                error = ApiClient.errorMessage(t)
            } finally {
                generatingImage = null
            }
        }
    }

    fun swipe(messageId: String) {
        if (busy) return
        error = null
        streaming = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ApiClient.swipe(messageId) { delta ->
                        mainHandler.post { streaming = (streaming ?: "") + delta }
                    }
                }
                val fresh = withContext(Dispatchers.IO) { ApiClient.api().messages(chatId) }
                messages = fresh
            } catch (t: Throwable) {
                error = ApiClient.errorMessage(t)
            } finally {
                streaming = null
            }
        }
    }

    val path = remember(messages) { activePath(messages) }
    val extraItems = if (pendingUser != null || streaming != null) 2 else 0
    val itemCount = path.size + extraItems

    LaunchedEffect(itemCount, streaming?.length) {
        if (itemCount > 0) {
            runCatching { listState.scrollToItem(itemCount - 1) }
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
                            text = formatText(title),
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
                            noteDraft = chat?.authorNote ?: ""
                            worldDraft = chat?.worldInfo ?: ""
                            showNote = true
                            scope.launch {
                                templates = runCatching {
                                    withContext(Dispatchers.IO) { ApiClient.api().templates() }
                                }.getOrDefault(emptyList())
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Author note",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .navigationBarsPadding(),
                    ) {
                        if (error != null) {
                            Text(
                                text = error ?: "",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp),
                            )
                        }
                        EmojiSymbolBar(
                            onInsert = { input += it },
                            modifier = Modifier.padding(start = 10.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                placeholder = { Text("Message...") },
                                shape = RoundedCornerShape(22.dp),
                                maxLines = 4,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = { send() },
                                enabled = !busy && input.isNotBlank(),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.size(50.dp),
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send")
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                when {
                    loading -> androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                    )
                    path.isEmpty() && !busy -> EmptyHint(
                        title = "No messages yet",
                        message = "Write the first message.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(
                            items = path,
                            key = { _, m -> m.id ?: m.hashCode() },
                        ) { index, message ->
                            val role = message.role ?: "assistant"
                            val isLast = index == path.lastIndex
                            if (role == "system") {
                                SystemBubble(message.activeText())
                            } else {
                                MessageBubble(
                                    text = message.activeText(),
                                    isUser = role == "user",
                                    onSwipe = if (
                                        isLast && role == "assistant" && !busy &&
                                        message.id != null && message.parentId != null
                                    ) {
                                        { swipe(message.id) }
                                    } else {
                                        null
                                    },
                                    imageUrl = message.imageUrl,
                                    imagining = generatingImage == message.id,
                                    onImagine = if (
                                        message.id != null && !busy && generatingImage == null
                                    ) {
                                        { imagine(message.id) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                        if (pendingUser != null) {
                            item(key = "pending-user") {
                                MessageBubble(text = pendingUser ?: "", isUser = true, onSwipe = null)
                            }
                        }
                        if (streaming != null) {
                            item(key = "streaming-assistant") {
                                MessageBubble(
                                    text = (streaming ?: "").ifBlank { "..." },
                                    isUser = false,
                                    onSwipe = null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNote) {
        AlertDialog(
            onDismissRequest = { showNote = false },
            shape = MaterialTheme.shapes.large,
            title = { Text("Chat notes") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Author note guides the tone. Leave empty to use the character default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        label = { Text("Author note") },
                        shape = MaterialTheme.shapes.medium,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EmojiSymbolBar(onInsert = { noteDraft += it })
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "World info and rules. Facts and rules the character always remembers in this chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = worldDraft,
                        onValueChange = { worldDraft = it },
                        label = { Text("World info") },
                        shape = MaterialTheme.shapes.medium,
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EmojiSymbolBar(onInsert = { worldDraft += it })
                    if (templates.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Templates (tap to add to world info)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        templates.forEach { template ->
                            val text = template.text ?: ""
                            if (text.isNotBlank()) {
                                TextButton(onClick = {
                                    worldDraft = if (worldDraft.isBlank()) text else worldDraft.trimEnd() + "\n" + text
                                }) { Text(template.name ?: "Template") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showNote = false
                    scope.launch {
                        try {
                            chat = withContext(Dispatchers.IO) {
                                ApiClient.api().updateChat(
                                    chatId,
                                    UpdateChatRequest(authorNote = noteDraft, worldInfo = worldDraft),
                                )
                            }
                        } catch (t: Throwable) {
                            error = ApiClient.errorMessage(t)
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNote = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MessageBubble(
    text: String,
    isUser: Boolean,
    onSwipe: (() -> Unit)?,
    imageUrl: String? = null,
    imagining: Boolean = false,
    onImagine: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
            val shape = if (isUser) {
                RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
            } else {
                RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
            }
            Surface(
                shape = shape,
                color = if (isUser) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.widthIn(max = 310.dp),
            ) {
                Text(
                    text = formatText(text),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                )
            }
            if (!imageUrl.isNullOrBlank()) {
                GeneratedImage(path = imageUrl)
            }
            if (onSwipe != null || onImagine != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onImagine != null) {
                        TextButton(onClick = onImagine, enabled = !imagining) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (imagining) "Creating..." else "Imagine (beta)")
                        }
                    }
                    if (onSwipe != null) {
                        TextButton(onClick = onSwipe) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Swipe")
                        }
                    }
                }
            }
        }
    }
}

/** Loads a generated message image with the auth header. */
@Composable
private fun GeneratedImage(path: String) {
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(path) { mutableStateOf(false) }
    LaunchedEffect(path) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = ApiClient.fetchBytes(path)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
        if (loaded != null) bitmap = loaded.asImageBitmap() else failed = true
    }
    val image = bitmap
    when {
        image != null -> Image(
            bitmap = image,
            contentDescription = "Generated image",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(MaterialTheme.shapes.medium),
        )
        !failed -> Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .height(110.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun SystemBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = formatText(text),
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
