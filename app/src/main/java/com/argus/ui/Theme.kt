package com.argus.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Палитра в духе chess.com: тёмно-серый фон и зелёные акценты. */
object C {
    val bg = Color(0xFF312E2B)
    val bar = Color(0xFF262421)
    val card = Color(0xFF262522)
    val cardHi = Color(0xFF3C3A37)
    val green = Color(0xFF81B64C)
    val greenDark = Color(0xFF45753C)
    val text = Color(0xFFFFFFFF)
    val text2 = Color(0xFFBABAB5)
    val text3 = Color(0xFF8B8987)
    val lightSq = Color(0xFFEEEED2)
    val darkSq = Color(0xFF769656)
    val lastMove = Color(0x99F5F682)
    val selected = Color(0xAABACA2B)
    val win = Color(0xFF81B64C)
    val loss = Color(0xFFE02828)
    val draw = Color(0xFF8B8987)
    val arrowBest = Color(0xCC81B64C)
    val arrowPlayed = Color(0xCCFFA459)
}

private val scheme = darkColorScheme(
    primary = C.green,
    onPrimary = Color.White,
    secondary = C.green,
    background = C.bg,
    onBackground = C.text,
    surface = C.card,
    onSurface = C.text,
    surfaceVariant = C.cardHi,
    onSurfaceVariant = C.text2,
    outline = C.text3
)

@Composable
fun ArgusTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme) {
        // без этого текст без явного цвета рисуется чёрным
        CompositionLocalProvider(LocalContentColor provides C.text, content = content)
    }
}
