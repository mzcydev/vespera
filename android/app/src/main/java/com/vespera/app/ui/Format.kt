package com.vespera.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Formats chat text: *text* is cursive (italic), **text** is bold,
 * __text__ is underlined.
 */
fun formatText(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length
    while (i < n) {
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        if (text.startsWith("__", i)) {
            val end = text.indexOf("__", i + 2)
            if (end > i + 2) {
                withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        if (text[i] == '*') {
            val end = text.indexOf('*', i + 1)
            if (end > i + 1) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        append(text[i])
        i++
    }
}

/** Adds one picked symbol to the end of a field. Honors an optional max length. */
fun String.appendSymbol(add: String, maxLength: Int? = null): String {
    val next = this + add
    return if (maxLength != null && next.length > maxLength) this else next
}

private val EMOJIS = listOf(
    "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇", "🙂", "🙃",
    "😉", "😌", "😍", "🥰", "😘", "😗", "😙", "😚", "😋", "😛", "😝", "😜",
    "🤪", "🤨", "🧐", "🤓", "😎", "🥳", "🤩", "😏", "😒", "😞", "😔", "😟",
    "😕", "🙁", "😣", "😖", "😫", "😩", "🥺", "😢", "😭", "😤", "😠", "😡",
    "🤬", "🤯", "😳", "🥵", "🥶", "😱", "😨", "😰", "😥", "😓", "🤗", "🤔",
    "🤭", "🤫", "😶", "😐", "😑", "😬", "🙄", "😯", "😲", "🥱", "😴", "🤤",
    "😪", "😵", "🤐", "🥴", "🤢", "🤮", "🤧", "😷", "🤒", "🤕", "😈", "👿",
    "👻", "💀", "👽", "🤖", "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "💕",
    "💔", "✨", "⭐", "🌙", "☀️", "🔥", "💧", "🌸", "🌹", "🍀", "🎵", "🎶",
    "🎉", "🎁", "🔮", "🕯️", "🍰", "☕", "🍷",
)

private val SYMBOLS = listOf(
    "★", "☆", "✦", "✧", "✩", "✪", "✫", "✬", "✭", "✮", "✯", "✰",
    "❀", "✿", "❁", "❃", "❋", "☀", "☁", "☂", "☃", "☾", "☽", "♠",
    "♣", "♥", "♦", "♡", "♢", "♤", "♧", "♪", "♫", "♬", "♭", "♮",
    "♯", "✓", "✔", "✕", "✖", "✗", "✘", "→", "←", "↑", "↓", "↔",
    "⇒", "⇐", "⇔", "•", "◦", "▪", "▫", "◆", "◇", "○", "●", "◉",
    "□", "■", "▲", "▼", "►", "◄", "※", "§", "¶", "†", "‡", "‰",
    "°", "±", "×", "÷", "≠", "≤", "≥", "≈", "∞", "√", "∑", "∏",
    "∫", "∂", "∆", "π", "Ω", "α", "β", "γ", "δ", "ε", "ζ", "η",
    "θ", "λ", "μ", "σ", "τ", "φ", "χ", "ψ", "ω", "Ж", "Д", "Я",
    "ж", "д", "я", "山", "月", "火", "水", "木", "金", "土", "日",
    "花", "愛", "心", "夢", "星", "©", "®", "™", "€", "£", "¥",
    "¢", "¿", "¡", "«", "»", "“", "”", "‘", "’", "…", "—", "–",
    "·", "〜", "々",
)

/** Two small buttons that open an emoji grid or a symbol grid. */
@Composable
fun EmojiSymbolBar(
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var openMenu by remember { mutableStateOf<String?>(null) }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            TextButton(onClick = {
                openMenu = if (openMenu == "emoji") null else "emoji"
            }) {
                Text("😊 Emoji", style = MaterialTheme.typography.labelMedium)
            }
            PickerMenu(
                expanded = openMenu == "emoji",
                items = EMOJIS,
                onDismiss = { if (openMenu == "emoji") openMenu = null },
                onPick = onInsert,
            )
        }
        Box {
            TextButton(onClick = {
                openMenu = if (openMenu == "symbol") null else "symbol"
            }) {
                Text("✦ Symbols", style = MaterialTheme.typography.labelMedium)
            }
            PickerMenu(
                expanded = openMenu == "symbol",
                items = SYMBOLS,
                onDismiss = { if (openMenu == "symbol") openMenu = null },
                onPick = onInsert,
            )
        }
    }
}

@Composable
private fun PickerMenu(
    expanded: Boolean,
    items: List<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Column {
            items.chunked(8).forEach { row ->
                Row {
                    row.forEach { ch ->
                        Text(
                            text = ch,
                            fontSize = 20.sp,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPick(ch) }
                                .wrapContentSize(Alignment.Center),
                        )
                    }
                }
            }
        }
    }
}
