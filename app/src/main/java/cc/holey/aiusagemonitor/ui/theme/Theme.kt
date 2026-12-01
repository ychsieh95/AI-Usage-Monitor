package cc.holey.aiusagemonitor.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import cc.holey.aiusagemonitor.model.Provider

private val LightColors = lightColorScheme(
    primary = Color(0xFF355F5B),
    secondary = Color(0xFF65558F),
    background = Color(0xFFF8FAF8),
    surface = Color(0xFFF8FAF8),
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FD2CB),
    secondary = Color(0xFFCFBDFE),
    background = Color(0xFF101413),
    surface = Color(0xFF101413),
    error = Color(0xFFFFB4AB),
)

@Composable
fun UsageMonitorTheme(
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val darkTheme = isSystemInDarkTheme()
    val colors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (darkTheme) {
        DarkColors
    } else {
        LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** Default card accent as 0xAARRGGBB. */
fun defaultProviderAccentArgb(provider: Provider): Long = when (provider) {
    Provider.CLAUDE -> 0xFF7653A6
    Provider.CODEX -> 0xFF087F77
    Provider.GEMINI -> 0xFF2F68C5
    Provider.GROK -> 0xFFB14F2C
}

/** [overrideArgb] is the user's card color from settings; null keeps the provider default. */
fun providerAccent(provider: Provider, overrideArgb: Long? = null): Color =
    Color(overrideArgb ?: defaultProviderAccentArgb(provider))

/** Card color choices offered in provider settings. Mid-tone so text and bars stay legible in both themes. */
val ProviderColorChoices: List<Long> = listOf(
    0xFF7653A6, // purple
    0xFF087F77, // teal
    0xFF2F68C5, // blue
    0xFFB14F2C, // rust
    0xFFC0392B, // red
    0xFFC2185B, // pink
    0xFFD97706, // amber
    0xFF2E7D32, // green
    0xFF0277BD, // sky
    0xFF5D6B78, // slate
)
