package sy.aqari.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AqariColors = darkColorScheme(
    primary = AqariGold,
    onPrimary = AqariBlack,
    secondary = AqariGoldLight,
    onSecondary = AqariBlack,
    tertiary = AqariGoldLight,
    background = AqariBlack,
    surface = AqariSurface,
    surfaceVariant = AqariSurfaceAlt,
    onBackground = AqariText,
    onSurface = AqariText,
    onSurfaceVariant = AqariMuted,
    outline = AqariLine,
    outlineVariant = AqariLine,
    primaryContainer = AqariGold.copy(alpha = 0.16f),
    onPrimaryContainer = AqariGoldLight,
    secondaryContainer = AqariSurfaceAlt,
    onSecondaryContainer = AqariText
)

@Composable
fun AqariTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AqariColors, content = content)
}
