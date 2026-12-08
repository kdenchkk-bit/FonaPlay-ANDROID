package app.fonaplay

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class Pal(val bg: Color, val card: Color, val a1: Color, val a2: Color)

val Pals = linkedMapOf(
    "neon" to Pal(Color(0xFF0B0A14), Color(0xFF17152B), Color(0xFF8B5CF6), Color(0xFFEC4899)),
    "ocean" to Pal(Color(0xFF07111A), Color(0xFF0F2030), Color(0xFF22D3EE), Color(0xFF3B82F6)),
    "sunset" to Pal(Color(0xFF140A0A), Color(0xFF2A1613), Color(0xFFF97316), Color(0xFFEF4444)),
    "mint" to Pal(Color(0xFF07130F), Color(0xFF10261E), Color(0xFF34D399), Color(0xFF84CC16)),
)

val LocalPal = staticCompositionLocalOf { Pals.getValue("neon") }

@Composable
fun FonaTheme(content: @Composable () -> Unit) {
    val p = Pals[Repo.theme] ?: Pals.getValue("neon")
    val cs = darkColorScheme(
        primary = p.a1, secondary = p.a2, background = p.bg, surface = p.card,
        onPrimary = Color.White, onSurface = Color.White, onBackground = Color.White,
        surfaceVariant = p.card, onSurfaceVariant = Color(0xFFB8B5CC),
    )
    CompositionLocalProvider(LocalPal provides p) { MaterialTheme(colorScheme = cs, content = content) }
}
