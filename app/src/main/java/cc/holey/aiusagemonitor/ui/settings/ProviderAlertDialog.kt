@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cc.holey.aiusagemonitor.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.ProviderAlertSettings
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.components.ProviderLogo
import cc.holey.aiusagemonitor.ui.theme.ProviderColorChoices
import cc.holey.aiusagemonitor.ui.theme.defaultProviderAccentArgb
import cc.holey.aiusagemonitor.ui.theme.providerAccent

@Composable
fun ProviderAlertDialog(
    provider: Provider,
    alert: ProviderAlertSettings,
    accentArgb: Long?,
    onChange: (ProviderAlertSettings) -> Unit,
    onAccentChange: (Long?) -> Unit,
    foregroundSeconds: Int,
    foregroundChoices: List<Int>,
    onForegroundChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = providerAccent(provider, accentArgb)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(48.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    ProviderLogo(provider, size = 28.dp)
                }
                Column(Modifier.padding(start = 14.dp)) {
                    Text(provider.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.alert_settings_subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            CardColorPicker(provider, accentArgb, onAccentChange)
            ForegroundIntervalPicker(foregroundSeconds, foregroundChoices, accent, onForegroundChange)
            AlertOptionCard(
                icon = Icons.Default.Notifications,
                title = stringResource(R.string.low_usage_alert),
                detail = stringResource(R.string.low_usage_alert_detail),
                checked = alert.lowUsageAlertEnabled,
                accent = accent,
                onCheckedChange = { onChange(alert.copy(lowUsageAlertEnabled = it)) },
            ) {
                Text(
                    stringResource(R.string.alert_at, alert.lowUsageThresholdPercent),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = alert.lowUsageThresholdPercent.toFloat(),
                    onValueChange = { onChange(alert.copy(lowUsageThresholdPercent = it.toInt())) },
                    valueRange = Settings.THRESHOLD_RANGE.first.toFloat()..Settings.THRESHOLD_RANGE.last.toFloat(),
                    steps = 8,
                    enabled = alert.lowUsageAlertEnabled,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${Settings.THRESHOLD_RANGE.first}%", style = MaterialTheme.typography.labelSmall)
                    Text("${Settings.THRESHOLD_RANGE.last}%", style = MaterialTheme.typography.labelSmall)
                }
            }
            AlertOptionCard(
                icon = Icons.Default.RestartAlt,
                title = stringResource(R.string.reset_alert),
                detail = stringResource(R.string.reset_alert_detail),
                checked = alert.resetAlertEnabled,
                accent = accent,
                onCheckedChange = { onChange(alert.copy(resetAlertEnabled = it)) },
            )
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.done))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AlertOptionCard(
    icon: ImageVector,
    title: String,
    detail: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable (() -> Unit)? = null,
) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            }
            if (content != null) {
                Column(Modifier.padding(top = 16.dp)) { content() }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardColorPicker(provider: Provider, selectedArgb: Long?, onSelect: (Long?) -> Unit) {
    val defaultArgb = defaultProviderAccentArgb(provider)
    val current = selectedArgb ?: defaultArgb
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Palette, null, tint = Color(current), modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(stringResource(R.string.card_color), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.card_color_detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (selectedArgb != null && selectedArgb != defaultArgb) {
                    TextButton(onClick = { onSelect(null) }) { Text(stringResource(R.string.card_color_reset)) }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProviderColorChoices.forEachIndexed { index, argb ->
                    val selected = argb == current
                    val label = if (argb == defaultArgb) {
                        stringResource(R.string.card_color_default_option)
                    } else {
                        stringResource(R.string.card_color_option, index + 1)
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .border(
                                width = if (selected) 3.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape,
                            )
                            .padding(if (selected) 5.dp else 0.dp)
                            .background(Color(argb), CircleShape)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(if (argb == defaultArgb) null else argb) },
                            )
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ForegroundIntervalPicker(selected: Int, choices: List<Int>, accent: Color, onSelect: (Int) -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, null, tint = accent, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(stringResource(R.string.foreground), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.foreground_detail, intervalLabel(Settings.DEFAULT_FOREGROUND_SECONDS)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // Choices aren't evenly spaced (30…600 s), so the slider moves between their positions, not raw seconds.
            val index = choices.indexOf(selected).takeIf { it >= 0 }
                ?: choices.indices.minBy { kotlin.math.abs(choices[it] - selected) }
            Text(
                intervalLabel(choices[index]),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Slider(
                value = index.toFloat(),
                onValueChange = { v ->
                    val sec = choices[kotlin.math.round(v).toInt().coerceIn(choices.indices)]
                    if (sec != selected) onSelect(sec)
                },
                valueRange = 0f..(choices.size - 1).toFloat(),
                steps = (choices.size - 2).coerceAtLeast(0),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(intervalLabel(choices.first()), style = MaterialTheme.typography.labelSmall)
                Text(intervalLabel(choices.last()), style = MaterialTheme.typography.labelSmall)
            }
            if (selected <= Settings.FAST_FOREGROUND_SECONDS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Default.WarningAmber, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
                    Text(
                        stringResource(R.string.foreground_fast_warning, intervalLabel(Settings.DEFAULT_FOREGROUND_SECONDS)),
                        modifier = Modifier.padding(start = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

/** Whole minutes from 60 s up ("2 min"); anything else in seconds ("30 sec"). */
@Composable
private fun intervalLabel(seconds: Int): String =
    if (seconds >= 60 && seconds % 60 == 0) stringResource(R.string.minutes_short, seconds / 60)
    else stringResource(R.string.seconds_short, seconds)
