package app.fonaplay

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class Pal(val bg: Color, val card: Color, val a1: Color, val a2: Color, val border: Color)

/** Палитры из ПК-версии (тёмные). По умолчанию «Океан», как на ПК. */
val Pals = linkedMapOf(
    "ocean" to Pal(Color(0xFF04121C), Color(0xFF0A2231), Color(0xFF0EA5E9), Color(0xFF22D3EE), Color(0xFF14506B)),
    "neon" to Pal(Color(0xFF070716), Color(0xFF14123A), Color(0xFF6A3DF7), Color(0xFF4A5CF0), Color(0xFF2A2370)),
    "midnight" to Pal(Color(0xFF050816), Color(0xFF0E1740), Color(0xFF3B6CFF), Color(0xFF6EA8FF), Color(0xFF243A8A)),
    "graphite" to Pal(Color(0xFF0E0F13), Color(0xFF1A1D25), Color(0xFF3B82F6), Color(0xFF6AA8FF), Color(0xFF2B2F3A)),
    "cyber" to Pal(Color(0xFF0D0221), Color(0xFF1B0840), Color(0xFFFF2BD6), Color(0xFF00D9FF), Color(0xFF4A1A7A)),
    "aurora" to Pal(Color(0xFF04141A), Color(0xFF0B2833), Color(0xFF14B8A6), Color(0xFF8B5CF6), Color(0xFF1C5B66)),
    "emerald" to Pal(Color(0xFF05140E), Color(0xFF0B2A1F), Color(0xFF10B981), Color(0xFF34D399), Color(0xFF14573D)),
    "sunset" to Pal(Color(0xFF190A13), Color(0xFF2D1420), Color(0xFFFF5E62), Color(0xFFFF9966), Color(0xFF5A2A3D)),
    "lava" to Pal(Color(0xFF140606), Color(0xFF2A100E), Color(0xFFE11D48), Color(0xFFFF7A18), Color(0xFF6A1F1A)),
    "gold" to Pal(Color(0xFF100D06), Color(0xFF211A0B), Color(0xFFB8860B), Color(0xFFE0A526), Color(0xFF5C4818)),
)

val LocalPal = staticCompositionLocalOf { Pals.getValue("ocean") }

@Composable
fun FonaTheme(content: @Composable () -> Unit) {
    val p = Pals[Repo.theme] ?: Pals.getValue("ocean")
    val white = Color(0xFFF2FAFF)
    val cs = darkColorScheme(
        primary = p.a1, secondary = p.a2, background = p.bg, surface = p.card,
        onPrimary = Color.White, onSecondary = Color.White, onSurface = white, onBackground = white,
        surfaceVariant = p.card, onSurfaceVariant = Color(0xFFB9D6E3),
        surfaceContainerHigh = p.card, outline = p.border,
    )
    // Главное: по умолчанию весь текст и иконки белые (раньше внутри Scaffold с прозрачным фоном был чёрный).
    CompositionLocalProvider(LocalPal provides p, LocalContentColor provides white) {
        MaterialTheme(colorScheme = cs, content = content)
    }
}
