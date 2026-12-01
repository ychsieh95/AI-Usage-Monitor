@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cc.holey.aiusagemonitor.ui.signin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.SignInState
import cc.holey.aiusagemonitor.ui.components.ProviderLogo
import cc.holey.aiusagemonitor.ui.theme.providerAccent
import kotlinx.coroutines.delay
import kotlin.math.max

@Composable
fun SignInSheet(
    state: SignInState,
    provider: Provider,
    importFileHint: String,
    importRotatesTokens: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
    onRetry: (Provider) -> Unit,
    onUseBrowserRedirect: (Provider) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onImport: (Provider, String) -> Unit,
    accentArgb: Long? = null,
) {
    var input by remember(state) { mutableStateOf("") }
    var advancedVisible by rememberSaveable(provider) { mutableStateOf(false) }
    var importedJson by rememberSaveable(provider) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = providerAccent(provider, accentArgb).copy(alpha = 0.16f),
                ) {
                    ProviderLogo(provider, modifier = Modifier.padding(12.dp), size = 28.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = stringResource(R.string.sign_in_to, provider.displayName),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.sign_in_securely),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SignInContent(
                state = state,
                input = input,
                onInputChange = { input = it },
                onSubmit = onSubmit,
                onRetry = onRetry,
                onUseBrowserRedirect = onUseBrowserRedirect,
                onOpenBrowser = onOpenBrowser,
            )
            HorizontalDivider()
            TextButton(onClick = { advancedVisible = !advancedVisible }) {
                Text(stringResource(R.string.advanced_import))
                Icon(
                    if (advancedVisible) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                )
            }
            AnimatedVisibility(advancedVisible) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (importRotatesTokens) {
                        Text(
                            text = stringResource(R.string.import_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        text = stringResource(R.string.paste_file_contents, importFileHint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = importedJson,
                        onValueChange = { importedJson = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.credentials_json)) },
                        minLines = 4,
                    )
                    OutlinedButton(
                        onClick = { onImport(provider, importedJson) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = importedJson.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.import_credentials))
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SignInContent(
    state: SignInState,
    input: String,
    onInputChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onRetry: (Provider) -> Unit,
    onUseBrowserRedirect: (Provider) -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    when (state) {
        is SignInState.AwaitingBrowser -> {
            if (!state.pasteRequired) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.waiting_browser))
                }
            }
            Text(
                text = state.pasteHint,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(
                        if (state.pasteRequired) {
                            stringResource(R.string.paste_required)
                        } else {
                            stringResource(R.string.paste_fallback)
                        },
                    )
                },
                minLines = 2,
            )
            Button(
                onClick = { onSubmit(input) },
                modifier = Modifier.fillMaxWidth(),
                enabled = input.isNotBlank(),
            ) {
                Text(stringResource(R.string.continue_label))
            }
            TextButton(
                onClick = { onOpenBrowser(state.authorizeUrl) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.open_again))
            }
        }
        is SignInState.AwaitingDeviceCode -> {
            val context = LocalContext.current
            var secondsRemaining by remember(state.expiresAtEpochSec) {
                mutableStateOf(secondsUntil(state.expiresAtEpochSec))
            }
            LaunchedEffect(state.expiresAtEpochSec) {
                while (secondsRemaining > 0) {
                    delay(1_000)
                    secondsRemaining = secondsUntil(state.expiresAtEpochSec)
                }
            }
            fun copyCode() {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText(context.getString(R.string.device_code_clip_label), state.userCode),
                )
            }

            Text(
                text = stringResource(R.string.device_code_instruction),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = state.userCode,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
            TextButton(
                onClick = ::copyCode,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.copy_device_code))
            }
            Text(
                text = if (secondsRemaining > 0) {
                    stringResource(R.string.device_code_expires_in, formatCountdown(secondsRemaining))
                } else {
                    stringResource(R.string.device_code_expired)
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    copyCode()
                    onOpenBrowser(state.verificationUrl)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = secondsRemaining > 0,
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.open_sign_in_page))
            }
            TextButton(
                onClick = { onUseBrowserRedirect(state.provider) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.use_browser_redirect))
            }
        }
        is SignInState.Exchanging -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.finishing_sign_in))
        }
        is SignInState.Failed -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Default.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Button(
                onClick = { onRetry(state.provider) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.try_again))
            }
            if (state.provider == Provider.CODEX) {
                OutlinedButton(
                    onClick = { onUseBrowserRedirect(state.provider) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.codex_browser_fallback))
                }
            }
        }
        SignInState.Idle -> LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

private fun secondsUntil(epochSec: Long): Long = max(0, epochSec - System.currentTimeMillis() / 1_000)

private fun formatCountdown(seconds: Long): String {
    val minutes = seconds / 60
    val remainder = seconds % 60
    return "%d:%02d".format(minutes, remainder)
}
