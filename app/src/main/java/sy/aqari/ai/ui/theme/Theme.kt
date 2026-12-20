package sy.aqari.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AqariColors = darkColorScheme(
    primary = AqariGold,
    onPrimary = AqariBlack,
    secondary = AqariGoldLight,
    background = AqariBlack,
    surface = AqariSurface,
    onBackground = AqariText,
    onSurface = AqariText
)

@Composable
fun AqariTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AqariColors, content = content)
}
