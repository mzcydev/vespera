package com.vespera.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vespera.app.ui.ChatScreen
import com.vespera.app.ui.ChatsScreen
import com.vespera.app.ui.EditPersonaScreen
import com.vespera.app.ui.LoginScreen
import com.vespera.app.ui.MainShell
import com.vespera.app.ui.VesperaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Login : Screen
    data class Tabs(val tab: Tab = Tab.Discovery) : Screen
    data class CharacterChats(val character: CharacterDto, val from: Tab) : Screen
    data class EditPersona(val persona: PersonaDto?) : Screen
    data class Chat(
        val character: CharacterDto,
        val chat: ChatDto,
        val from: Tab,
        val backToCharacterChats: Boolean,
    ) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = SessionStore(this)
        ApiClient.setBaseUrl(session.baseUrl)
        ApiClient.initCookies(this)

        setContent {
            VesperaTheme {
                val scope = rememberCoroutineScope()
                var screen by remember {
                    mutableStateOf<Screen>(
                        if (session.loggedIn) Screen.Tabs() else Screen.Login
                    )
                }

                val context = LocalContext.current
                var update by remember { mutableStateOf<UpdateInfo?>(null) }
                var downloading by remember { mutableStateOf(false) }
                var progress by remember { mutableStateOf(0) }
                var updateError by remember { mutableStateOf<String?>(null) }

                // Check for a new app version when the app starts.
                LaunchedEffect(Unit) {
                    update = withContext(Dispatchers.IO) {
                        runCatching { Updater.check() }.getOrNull()
                    }
                }

                BackHandler(enabled = screen is Screen.CharacterChats || screen is Screen.Chat || screen is Screen.EditPersona) {
                    screen = when (val s = screen) {
                        is Screen.Chat -> if (s.backToCharacterChats) {
                            Screen.CharacterChats(s.character, s.from)
                        } else {
                            Screen.Tabs(s.from)
                        }
                        is Screen.CharacterChats -> Screen.Tabs(s.from)
                        is Screen.EditPersona -> Screen.Tabs(Tab.Profile)
                        else -> screen
                    }
                }

                when (val current = screen) {
                    Screen.Login -> LoginScreen(
                        initialServer = session.baseUrl,
                        onSuccess = { resp ->
                            session.loggedIn = true
                            session.baseUrl = ApiClient.currentBaseUrl()
                            session.username = resp.username ?: ""
                            screen = Screen.Tabs()
                        },
                    )

                    is Screen.Tabs -> MainShell(
                        currentTab = current.tab,
                        onSelectTab = { tab ->
                            if (tab != current.tab) screen = Screen.Tabs(tab)
                        },
                        username = session.username,
                        onOpenCharacter = { character ->
                            screen = Screen.CharacterChats(character, current.tab)
                        },
                        onOpenChat = { character, chat ->
                            screen = Screen.Chat(
                                character = character,
                                chat = chat,
                                from = current.tab,
                                backToCharacterChats = current.tab != Tab.Chats,
                            )
                        },
                        onEditPersona = { persona ->
                            screen = Screen.EditPersona(persona)
                        },
                        onLogout = {
                            scope.launch {
                                runCatching {
                                    withContext(Dispatchers.IO) { ApiClient.api().logout() }
                                }
                                ApiClient.clearCookies()
                                ApiClient.token = null
                                session.clear()
                                screen = Screen.Login
                            }
                        },
                    )

                    is Screen.EditPersona -> EditPersonaScreen(
                        persona = current.persona,
                        onBack = { screen = Screen.Tabs(Tab.Profile) },
                        onSaved = { screen = Screen.Tabs(Tab.Profile) },
                        onDeleted = { screen = Screen.Tabs(Tab.Profile) },
                    )

                    is Screen.CharacterChats -> ChatsScreen(
                        character = current.character,
                        onBack = { screen = Screen.Tabs(current.from) },
                        onOpenChat = { chat ->
                            screen = Screen.Chat(
                                character = current.character,
                                chat = chat,
                                from = current.from,
                                backToCharacterChats = true,
                            )
                        },
                    )

                    is Screen.Chat -> ChatScreen(
                        chatId = current.chat.id ?: "",
                        title = current.chat.title?.takeIf { it.isNotBlank() }
                            ?: (current.character.name ?: "Chat"),
                        onBack = {
                            screen = if (current.backToCharacterChats) {
                                Screen.CharacterChats(current.character, current.from)
                            } else {
                                Screen.Tabs(current.from)
                            }
                        },
                    )
                }

                val pending = update
                if (pending != null) {
                    AlertDialog(
                        onDismissRequest = { if (!downloading) update = null },
                        title = { Text("Update available") },
                        text = {
                            Text(
                                text = when {
                                    downloading -> "Downloading update... $progress%"
                                    updateError != null -> updateError ?: ""
                                    else -> "Vespera ${pending.versionName.ifBlank { pending.versionCode.toString() }} is ready. Update now to get the newest fixes and features."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !downloading,
                                onClick = {
                                    if (!Updater.canInstall(context)) {
                                        updateError = "Allow Vespera to install apps, then tap Update now again."
                                        Updater.openInstallPermission(context)
                                        return@TextButton
                                    }
                                    updateError = null
                                    downloading = true
                                    progress = 0
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching {
                                                Updater.download(context, pending) { pct ->
                                                    scope.launch { progress = pct }
                                                }
                                            }
                                        }
                                        downloading = false
                                        result.onSuccess { file ->
                                            runCatching { Updater.install(context, file) }
                                                .onSuccess { update = null }
                                                .onFailure { updateError = "Could not start the installer." }
                                        }.onFailure { e ->
                                            updateError = e.message ?: "Download failed."
                                        }
                                    }
                                },
                            ) {
                                Text(if (downloading) "Downloading..." else "Update now")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !downloading,
                                onClick = { update = null },
                            ) { Text("Later") }
                        },
                    )
                }
            }
        }
    }
}
