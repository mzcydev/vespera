package com.vespera.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.vespera.app.CharacterDto
import com.vespera.app.ChatDto
import com.vespera.app.PersonaDto
import com.vespera.app.Tab

/** Root screen after login: the five tabs with the bottom bar. */
@Composable
fun MainShell(
    currentTab: Tab,
    onSelectTab: (Tab) -> Unit,
    username: String,
    onOpenCharacter: (CharacterDto) -> Unit,
    onOpenChat: (CharacterDto, ChatDto) -> Unit,
    onEditPersona: (PersonaDto?) -> Unit,
    onLogout: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VesperaBackgroundBrush),
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = { VesperaBottomBar(selected = currentTab, onSelect = onSelectTab) },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                when (currentTab) {
                    Tab.Discovery -> DiscoveryScreen(onOpenCharacter = onOpenCharacter)
                    Tab.Search -> SearchScreen(onOpenCharacter = onOpenCharacter, onOpenChat = onOpenChat)
                    Tab.Create -> CreateCharacterScreen(onCreated = onOpenCharacter)
                    Tab.Chats -> AllChatsScreen(onOpenChat = onOpenChat)
                    Tab.Profile -> ProfileScreen(
                        username = username,
                        onLogout = onLogout,
                        onEditPersona = onEditPersona,
                    )
                }
            }
        }
    }
}
