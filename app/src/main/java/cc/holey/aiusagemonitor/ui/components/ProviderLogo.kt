package cc.holey.aiusagemonitor.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.model.Provider

/** The provider's own mark. Single-color marks (OpenAI, Grok) follow the theme's content color. */
@Composable
fun ProviderLogo(provider: Provider, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val logo = providerLogo(provider)
    if (logo.monochrome) {
        Icon(
            painter = painterResource(logo.res),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = modifier.size(size),
        )
    } else {
        Image(
            painter = painterResource(logo.res),
            contentDescription = null,
            modifier = modifier.size(size),
        )
    }
}

private class Logo(@DrawableRes val res: Int, val monochrome: Boolean)

private fun providerLogo(provider: Provider): Logo = when (provider) {
    Provider.CLAUDE -> Logo(R.drawable.ic_provider_claude, monochrome = false)
    Provider.CODEX -> Logo(R.drawable.ic_provider_codex, monochrome = true)
    Provider.GEMINI -> Logo(R.drawable.ic_provider_gemini, monochrome = false)
    Provider.GROK -> Logo(R.drawable.ic_provider_grok, monochrome = true)
}
