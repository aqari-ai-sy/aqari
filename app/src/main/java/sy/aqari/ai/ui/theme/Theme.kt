package sy.aqari.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColors = darkColorScheme(
    primary = AqariGold,
    onPrimary = AqariBlack,
    secondary = AqariGoldLight,
    background = AqariBlack,
    surface = AqariSurface,
    onBackground = AqariText,
    onSurface = AqariText
)

private val LightColors = lightColorScheme(
    primary = ColorTokens.gold,
    onPrimary = AqariBlack,
    secondary = ColorTokens.gold,
    background = AqariDay,
    surface = AqariDaySurface,
    onBackground = AqariInk,
    onSurface = AqariInk
)

private object ColorTokens {
    val gold = AqariGold
}

@Composable
fun AqariTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}
