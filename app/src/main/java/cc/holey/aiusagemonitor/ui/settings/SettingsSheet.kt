@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cc.holey.aiusagemonitor.ui.settings

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import cc.holey.aiusagemonitor.BuildConfig
import cc.holey.aiusagemonitor.ui.openEmail
import cc.holey.aiusagemonitor.ui.openInBrowser
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.AppLanguage
import cc.holey.aiusagemonitor.data.AppTheme
import cc.holey.aiusagemonitor.data.DateTimeFormat
import cc.holey.aiusagemonitor.ui.UsageFormat
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.CardStatus
import cc.holey.aiusagemonitor.ui.ProviderCardUi
import cc.holey.aiusagemonitor.ui.SettingsUiState

@Composable
fun SettingsSheet(
    state: SettingsUiState,
    cards: List<ProviderCardUi>,
    onDismiss: () -> Unit,
    onDisplayModeChange: (DisplayMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onDateTimeFormatChange: (DateTimeFormat) -> Unit,
    onWidgetSettings: () -> Unit,
    onBackgroundIntervalChange: (Int) -> Unit,
    onLowUsageAlertChange: (Boolean) -> Unit,
    onThresholdChange: (Int) -> Unit,
    onResetAlertChange: (Boolean) -> Unit,
    onSignIn: (Provider) -> Unit,
    onSignOut: (Provider) -> Unit,
    onReorder: () -> Unit,
    onAddWidget: () -> Unit,
    onStatusNotificationChange: (Boolean) -> Unit,
) {
    var signOutConfirmation by remember { mutableStateOf<Provider?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            SettingsTitle(stringResource(R.string.display))
            DisplayModeChoice(state.settings.displayMode, onDisplayModeChange)
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AppTheme.entries.forEachIndexed { index, theme ->
                    SegmentedButton(
                        selected = state.settings.theme == theme,
                        onClick = { onThemeChange(theme) },
                        shape = SegmentedButtonDefaults.itemShape(index, AppTheme.entries.size),
                    ) {
                        Text(
                            when (theme) {
                                AppTheme.SYSTEM -> stringResource(R.string.follow_system)
                                AppTheme.LIGHT -> stringResource(R.string.theme_light)
                                AppTheme.DARK -> stringResource(R.string.theme_dark)
                            },
                        )
                    }
                }
            }
            Text(stringResource(R.string.language), style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AppLanguage.entries.forEachIndexed { index, language ->
                    SegmentedButton(
                        selected = state.settings.language == language,
                        onClick = { onLanguageChange(language) },
                        shape = SegmentedButtonDefaults.itemShape(index, AppLanguage.entries.size),
                    ) {
                        Text(
                            when (language) {
                                AppLanguage.SYSTEM -> stringResource(R.string.follow_system)
                                AppLanguage.EN_US -> "English"
                                AppLanguage.ZH_TW -> "繁體中文"
                            },
                        )
                    }
                }
            }
            Text(stringResource(R.string.datetime_format), style = MaterialTheme.typography.labelLarge)
            val exampleTime = remember { System.currentTimeMillis() / 1000 }
            ChoiceDropdown(
                values = DateTimeFormat.entries,
                selected = state.settings.dateTimeFormat,
                label = { format ->
                    val example = UsageFormat.dateTimeExample(format, exampleTime)
                    if (format == DateTimeFormat.SYSTEM) stringResource(R.string.datetime_format_system, example) else example
                },
                onSelected = onDateTimeFormatChange,
            )
            OutlinedButton(onClick = onReorder, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.card_order))
            }
            SettingsTitle(stringResource(R.string.widget_title))
            Text(stringResource(R.string.widget_description), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onWidgetSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.widget_settings))
            }
            OutlinedButton(onClick = onAddWidget, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.add_widget))
            }
            SettingsTitle(stringResource(R.string.status_notification_title_setting))
            SwitchSetting(
                title = stringResource(R.string.status_notification),
                checked = state.settings.statusNotificationEnabled,
                onCheckedChange = onStatusNotificationChange,
            )
            Text(stringResource(R.string.status_notification_detail), style = MaterialTheme.typography.bodySmall)
            SettingsTitle(stringResource(R.string.refresh_intervals))
            Text(stringResource(R.string.background), style = MaterialTheme.typography.labelLarge)
            ChoiceDropdown(
                values = state.backgroundChoicesMin,
                selected = state.settings.backgroundRefreshMinutes,
                label = {
                    if (it == 0) {
                        stringResource(R.string.off)
                    } else {
                        stringResource(R.string.minutes_short, it)
                    }
                },
                onSelected = onBackgroundIntervalChange,
            )
            Text(stringResource(R.string.background_permission_detail), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.alerts_per_provider_detail), style = MaterialTheme.typography.bodySmall)
            SettingsTitle(stringResource(R.string.accounts))
            cards.forEach { card ->
                AccountRow(
                    card = card,
                    onSignIn = onSignIn,
                    onSignOut = { signOutConfirmation = it },
                )
            }
            HorizontalDivider()
            AboutSection()
        }
    }

    signOutConfirmation?.let { provider ->
        AlertDialog(
            onDismissRequest = { signOutConfirmation = null },
            title = { Text(stringResource(R.string.sign_out_question, provider.displayName)) },
            text = { Text(stringResource(R.string.sign_out_detail)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSignOut(provider)
                        signOutConfirmation = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { signOutConfirmation = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DisplayModeChoice(
    selected: DisplayMode,
    onSelected: (DisplayMode) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        DisplayMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelected(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, DisplayMode.entries.size),
            ) {
                Text(
                    if (mode == DisplayMode.REMAINING) {
                        stringResource(R.string.remaining)
                    } else {
                        stringResource(R.string.used)
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingsTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}

/** Who made the app and where to reach them. Values are names and addresses, so they are not translated. */
private object About {
    const val AUTHOR = "HOLEYAN (ychsieh95)"
    const val EMAIL = "contact@holey.cc"
    const val CONTACT_URL = "https://holey.cc/Tools/AiUsageMonitor/Contact"
    const val SOURCE_URL = "https://github.com/ychsieh95/AI-Usage-Monitor"
}

@Composable
private fun AboutSection() {
    val context = LocalContext.current
    SettingsTitle(stringResource(R.string.about))
    AboutRow(stringResource(R.string.about_version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    AboutRow(stringResource(R.string.about_author), About.AUTHOR)
    AboutRow(stringResource(R.string.about_email), About.EMAIL, Icons.Default.Email) { openEmail(context, About.EMAIL) }
    AboutRow(stringResource(R.string.about_contact_page), About.CONTACT_URL, Icons.AutoMirrored.Filled.OpenInNew) {
        openInBrowser(context, About.CONTACT_URL)
    }
    AboutRow(stringResource(R.string.about_source_code), About.SOURCE_URL, Icons.Default.Code) {
        openInBrowser(context, About.SOURCE_URL)
    }
    Text(
        text = stringResource(R.string.about_unofficial),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** One About line; [onClick] makes it a link, marked by [icon] and the primary color. */
@Composable
private fun AboutRow(label: String, value: String, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> ChoiceDropdown(
    values: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = label(selected),
            onValueChange = { },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            values.forEach { value ->
                DropdownMenuItem(
                    text = { Text(label(value)) },
                    onClick = {
                        onSelected(value)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun AccountRow(
    card: ProviderCardUi,
    onSignIn: (Provider) -> Unit,
    onSignOut: (Provider) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(card.provider.displayName, fontWeight = FontWeight.SemiBold)
            Text(
                text = card.accountLabel ?: if (card.status == CardStatus.SIGNED_OUT) {
                    stringResource(R.string.signed_out)
                } else {
                    stringResource(R.string.signed_in)
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (card.status == CardStatus.SIGNED_OUT) {
            TextButton(onClick = { onSignIn(card.provider) }) {
                Text(stringResource(R.string.sign_in))
            }
        } else {
            TextButton(
                onClick = { onSignOut(card.provider) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.sign_out))
            }
        }
    }
}
