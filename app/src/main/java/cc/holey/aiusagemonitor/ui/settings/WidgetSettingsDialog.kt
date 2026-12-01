@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cc.holey.aiusagemonitor.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.WidgetMode
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.theme.providerAccent

@Composable
fun WidgetSettingsDialog(
    mode: WidgetMode,
    providers: Set<Provider>,
    onModeChange: (WidgetMode) -> Unit,
    onProviderChange: (Provider, Boolean) -> Unit,
    onDismiss: () -> Unit,
    providerColors: Map<Provider, Long> = emptyMap(),
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Tune, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.padding(start = 14.dp)) {
                    Text(stringResource(R.string.widget_settings), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.widget_settings_subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.widget_style), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WidgetModeCard(WidgetMode.TEXT, mode == WidgetMode.TEXT, { onModeChange(WidgetMode.TEXT) }, Modifier.weight(1f))
                    WidgetModeCard(WidgetMode.PROGRESS_BAR, mode == WidgetMode.PROGRESS_BAR, { onModeChange(WidgetMode.PROGRESS_BAR) }, Modifier.weight(1f))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.widget_providers), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.widget_providers_detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Provider.entries.forEach { provider ->
                            val checked = provider in providers
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onProviderChange(provider, !checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(12.dp).background(providerAccent(provider, providerColors[provider]), CircleShape))
                                Text(provider.displayName, Modifier.weight(1f).padding(start = 14.dp), fontWeight = FontWeight.Medium)
                                Switch(checked = checked, onCheckedChange = { onProviderChange(provider, it) })
                            }
                        }
                    }
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun WidgetModeCard(mode: WidgetMode, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(modifier = modifier.clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), color = container) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(if (mode == WidgetMode.TEXT) R.string.text_mode else R.string.progress_bar_mode), color = content, fontWeight = FontWeight.SemiBold)
                if (selected) Icon(Icons.Default.Check, null, tint = content, modifier = Modifier.size(18.dp))
            }
            if (mode == WidgetMode.TEXT) {
                Text("68%", style = MaterialTheme.typography.headlineSmall, color = content, fontWeight = FontWeight.Bold)
            } else {
                Text("68%", color = content, fontWeight = FontWeight.Bold)
                Box(Modifier.fillMaxWidth().height(7.dp).background(content.copy(alpha = 0.18f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(0.68f).height(7.dp).background(content, CircleShape))
                }
            }
        }
    }
}
