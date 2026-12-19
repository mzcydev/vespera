package com.vespera.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.vespera.app.BuildConfig
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vespera.app.ApiClient
import com.vespera.app.PersonaDto
import com.vespera.app.SessionDto
import com.vespera.app.TwoFactorCodeRequest
import com.vespera.app.TwoFactorSetupDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun formatTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return runCatching {
        val instant = Instant.parse(iso)
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(instant)
    }.getOrDefault(iso)
}

@Composable
fun ProfileScreen(
    username: String,
    onLogout: () -> Unit,
    onEditPersona: (PersonaDto?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var personas by remember { mutableStateOf<List<PersonaDto>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<SessionDto>>(emptyList()) }
    var twoFaEnabled by remember { mutableStateOf(false) }
    var twoFaSetup by remember { mutableStateOf<TwoFactorSetupDto?>(null) }
    var twoFaCode by remember { mutableStateOf("") }
    var twoFaRecovery by remember { mutableStateOf<List<String>>(emptyList()) }
    var twoFaError by remember { mutableStateOf<String?>(null) }
    var twoFaBusy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            val result = withContext(Dispatchers.IO) {
                val api = ApiClient.api()
                Triple(
                    api.personas(),
                    runCatching { api.sessions() }.getOrDefault(emptyList()),
                    runCatching { api.twoFactorStatus() }.getOrNull(),
                )
            }
            personas = result.first
            sessions = result.second
            twoFaEnabled = result.third?.enabled ?: false
        } catch (t: Throwable) {
            error = ApiClient.errorMessage(t)
        } finally {
            loading = false
        }
    }

    fun startTwoFaSetup() {
        if (twoFaBusy) return
        twoFaBusy = true
        twoFaError = null
        scope.launch {
            try {
                twoFaSetup = withContext(Dispatchers.IO) { ApiClient.api().twoFactorSetup() }
            } catch (t: Throwable) {
                twoFaError = ApiClient.errorMessage(t)
            } finally {
                twoFaBusy = false
            }
        }
    }

    fun enableTwoFa() {
        val code = twoFaCode.trim()
        if (code.isBlank()) {
            twoFaError = "Enter the 6-digit code from your authenticator app."
            return
        }
        if (twoFaBusy) return
        twoFaBusy = true
        twoFaError = null
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api().twoFactorEnable(TwoFactorCodeRequest(code))
                }
                twoFaEnabled = true
                twoFaSetup = null
                twoFaCode = ""
                twoFaRecovery = res.recoveryCodes ?: emptyList()
            } catch (t: Throwable) {
                twoFaError = ApiClient.errorMessage(t)
            } finally {
                twoFaBusy = false
            }
        }
    }

    fun disableTwoFa() {
        val code = twoFaCode.trim()
        if (code.isBlank()) {
            twoFaError = "Enter the code from your authenticator app."
            return
        }
        if (twoFaBusy) return
        twoFaBusy = true
        twoFaError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ApiClient.api().twoFactorDisable(TwoFactorCodeRequest(code))
                }
                twoFaEnabled = false
                twoFaCode = ""
                twoFaRecovery = emptyList()
            } catch (t: Throwable) {
                twoFaError = ApiClient.errorMessage(t)
            } finally {
                twoFaBusy = false
            }
        }
    }

    fun revokeSession(session: SessionDto) {
        val id = session.id ?: return
        scope.launch {
            try {
                withContext(Dispatchers.IO) { ApiClient.api().logoutSession(id) }
                if (session.current) {
                    onLogout()
                } else {
                    reloadKey++
                }
            } catch (t: Throwable) {
                error = ApiClient.errorMessage(t)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        TabHeader(title = "Profile")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer),
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (username.ifBlank { "V" }).take(1).uppercase(),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = formatText(username.ifBlank { "Owner" }),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Owner account",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Name",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatText(username.ifBlank { "Owner" }),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Personas",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onEditPersona(null) }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
                if (loading) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                } else if (error != null) {
                    Text(
                        text = error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = { reloadKey++ }) { Text("Retry") }
                } else if (personas.isEmpty()) {
                    Text(
                        text = "No personas yet. A default \"User\" persona is added when you start your first chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    personas.forEach { persona ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onEditPersona(persona) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatText(persona.name ?: "Persona"),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (persona.isDefault) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Default",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                val desc = persona.description
                                if (!desc.isNullOrBlank()) {
                                    Text(
                                        text = formatText(desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Two-factor authentication",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (twoFaEnabled) {
                        "2FA is on for this account."
                    } else {
                        "Use an authenticator app (like Google Authenticator, Authy or Aegis) for an extra login code."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                if (twoFaEnabled) {
                    OutlinedTextField(
                        value = twoFaCode,
                        onValueChange = { twoFaCode = it },
                        label = { Text("Authenticator code") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { disableTwoFa() },
                        enabled = !twoFaBusy,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Turn off 2FA")
                    }
                } else {
                    val setup = twoFaSetup
                    if (setup == null) {
                        OutlinedButton(
                            onClick = { startTwoFaSetup() },
                            enabled = !twoFaBusy,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Text("Set up 2FA")
                        }
                    } else {
                        Text(
                            text = "Add this key to your authenticator app:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        val otpauth = setup.otpauthUrl
                        if (!otpauth.isNullOrBlank()) {
                            Button(
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(otpauth))
                                        context.startActivity(intent)
                                    } catch (e: ActivityNotFoundException) {
                                        twoFaError = "No authenticator app found. Add the key by hand."
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Open in authenticator app")
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(
                            text = "Or add this key by hand:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = setup.secret ?: "",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!setup.otpauthUrl.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = setup.otpauthUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = twoFaCode,
                            onValueChange = { twoFaCode = it },
                            label = { Text("Authenticator code") },
                            placeholder = { Text("6-digit code") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { enableTwoFa() },
                            enabled = !twoFaBusy,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Text("Enable 2FA")
                        }
                    }
                    if (twoFaRecovery.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Save these recovery codes",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Each code works once if you lose your phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = twoFaRecovery.joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (twoFaError != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = twoFaError ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Connected devices",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                if (sessions.isEmpty()) {
                    Text(
                        text = "No active devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    sessions.forEach { session ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = session.device ?: "Device",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (session.current) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "This device",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Text(
                                    text = "Signed in: ${formatTime(session.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val ip = session.ip
                                Text(
                                    text = "Last active: ${formatTime(session.lastSeenAt)}" + if (ip.isNullOrBlank()) "" else " · $ip",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { revokeSession(session) }) { Text("Log out") }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Server",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = ApiClient.currentBaseUrl(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        OutlinedButton(
            onClick = onLogout,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(52.dp),
        ) {
            Text("Log out")
        }
        Spacer(Modifier.height(10.dp))
        val versionLabel = when (BuildConfig.RELEASE_CHANNEL.lowercase()) {
            "release" -> "Release ${BuildConfig.VERSION_NAME}"
            "prerelease", "pre-release", "alpha" -> "Alpha ${BuildConfig.VERSION_NAME}"
            else -> "Development Edition"
        }
        Text(
            text = "Vespera · $versionLabel · ${BuildConfig.GIT_BRANCH}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
    }
}
