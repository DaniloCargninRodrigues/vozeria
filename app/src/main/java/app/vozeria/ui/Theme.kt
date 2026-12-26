package app.vozeria.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Mesmas cores do protótipo.
object VozeriaColors {
    val Ground = Color(0xFF0B0B0D)
    val Surface = Color(0xFF16161C)
    val Border = Color(0xFF2A2A33)
    val Text = Color(0xFFF4F4F5)
    val Muted = Color(0xFFA1A1AA)
    val Faded = Color(0xFF71717A)
    val NextLine = Color(0xFFE4E4E7)
    val Divider = Color(0xFF1F1F26)
    val Lane = Color(0xFF3F3F46)
    val Lime = Color(0xFFC8F560)
}

@Composable
fun VozeriaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = VozeriaColors.Lime,
            onPrimary = VozeriaColors.Ground,
            background = VozeriaColors.Ground,
            onBackground = VozeriaColors.Text,
            surface = VozeriaColors.Surface,
            onSurface = VozeriaColors.Text,
            outline = VozeriaColors.Border,
        ),
        content = content,
    )
}
