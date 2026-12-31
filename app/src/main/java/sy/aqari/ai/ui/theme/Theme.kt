package sy.aqari.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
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

private val AqariShapes = Shapes(
    extraSmall = RoundedCornerShape(9.dp),
    small = RoundedCornerShape(13.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(23.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AqariTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AqariColors, shapes = AqariShapes, content = content)
}
