@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cc.holey.aiusagemonitor.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.auth.TokenOrigin
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.CardStatus
import cc.holey.aiusagemonitor.ui.CreditsUi
import cc.holey.aiusagemonitor.ui.DashboardUiState
import cc.holey.aiusagemonitor.ui.ProviderCardUi
import cc.holey.aiusagemonitor.ui.Severity
import cc.holey.aiusagemonitor.ui.WindowUi
import cc.holey.aiusagemonitor.ui.components.SecondaryMeter
import cc.holey.aiusagemonitor.ui.components.UsageMeter
import cc.holey.aiusagemonitor.ui.theme.UsageMonitorTheme
import cc.holey.aiusagemonitor.ui.theme.providerAccent
import cc.holey.aiusagemonitor.ui.components.ProviderLogo

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    contentPadding: PaddingValues,
    onRefresh: () -> Unit,
    onDisplayModeChange: (DisplayMode) -> Unit,
    onSignIn: (Provider) -> Unit,
    onSignOut: (Provider) -> Unit,
    onReorder: () -> Unit = {},
    onProviderSettings: (Provider) -> Unit = {},
    onProviderHistory: (Provider) -> Unit = {},
) {
    val signedIn = state.cards.filter { it.status != CardStatus.SIGNED_OUT }
    val signedOut = state.cards.filter { it.status == CardStatus.SIGNED_OUT }
    var signOutConfirmation by rememberSaveable { mutableStateOf<Provider?>(null) }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DashboardControls(state, onDisplayModeChange)
            TextButton(onClick = onReorder, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.card_order))
            }
            signedIn.forEach { card ->
                ProviderCard(
                    card = card,
                    displayMode = state.displayMode,
                    onSignIn = onSignIn,
                    onRetry = onRefresh,
                    onSignOut = { signOutConfirmation = it },
                    onSettings = onProviderSettings,
                    onHistory = onProviderHistory,
                )
            }
            if (signedOut.isNotEmpty()) {
                SignedOutProviders(signedOut, onSignIn)
            }
            Spacer(Modifier.height(4.dp))
        }
        if (state.isRefreshing) {
            LinearProgressIndicator(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            )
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
private fun DashboardControls(
    state: DashboardUiState,
    onDisplayModeChange: (DisplayMode) -> Unit,
) {
    Column(
        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.overview),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.overview_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = state.cards.mapNotNull { it.fetchedAgoText }.firstOrNull()
                    ?: stringResource(R.string.not_updated),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            DisplayMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.displayMode == mode,
                    onClick = { onDisplayModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = DisplayMode.entries.size,
                    ),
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
}

@Composable
private fun ProviderCard(
    card: ProviderCardUi,
    displayMode: DisplayMode,
    onSignIn: (Provider) -> Unit,
    onRetry: () -> Unit,
    onSignOut: (Provider) -> Unit,
    onSettings: (Provider) -> Unit,
    onHistory: (Provider) -> Unit = {},
) {
    val accent = providerAccent(card.provider, card.accentArgb)
    var expanded by rememberSaveable(card.provider) { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(accent),
            )
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProviderHeader(card, accent, onSettings, onHistory)
                when (card.status) {
                    CardStatus.SIGNED_OUT -> Unit
                    CardStatus.LOADING -> LoadingContent()
                    CardStatus.ERROR -> ErrorBlock(card, onSignIn, onRetry, onSignOut)
                    CardStatus.OK, CardStatus.STALE -> {
                        Column(Modifier.alpha(if (card.status == CardStatus.STALE) 0.58f else 1f)) {
                            PrimaryMeters(card.primaryWindows, displayMode, accent)
                            CompactFacts(card)
                        }
                        if (card.limitReached) LimitReachedBlock()
                        if (card.status == CardStatus.STALE) {
                            ErrorBlock(card, onSignIn, onRetry, onSignOut)
                        }
                        if (card.secondaryWindows.isNotEmpty()) {
                            TextButton(
                                onClick = { expanded = !expanded },
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                Text(
                                    if (expanded) {
                                        stringResource(R.string.hide_more_limits)
                                    } else {
                                        stringResource(R.string.more_limits, card.secondaryWindows.size)
                                    },
                                )
                                Icon(
                                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                )
                            }
                            AnimatedVisibility(expanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    card.secondaryWindows.forEach { window ->
                                        SecondaryMeter(window, displayMode, accent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderHeader(card: ProviderCardUi, accent: Color, onSettings: (Provider) -> Unit, onHistory: (Provider) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(accent.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            ProviderLogo(card.provider, size = 26.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = card.provider.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                card.planLabel?.let {
                    Text(
                        text = stringResource(R.string.plan_separator, it),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            card.accountLabel?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (card.tokenOrigin == TokenOrigin.IMPORTED) {
            AssistChip(
                onClick = { },
                label = { Text(stringResource(R.string.shared_desktop)) },
            )
        }
        IconButton(onClick = { onHistory(card.provider) }) {
            Icon(Icons.Default.History, stringResource(R.string.provider_history, card.provider.displayName))
        }
        IconButton(onClick = { onSettings(card.provider) }) {
            Icon(Icons.Default.Settings, stringResource(R.string.provider_alert_settings, card.provider.displayName))
        }
    }
}

@Composable
private fun PrimaryMeters(
    windows: List<WindowUi>,
    displayMode: DisplayMode,
    accent: Color,
) {
    if (windows.isEmpty()) {
        Text(
            text = stringResource(R.string.no_limits_available),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        windows.forEachIndexed { index, window ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            UsageMeter(window, displayMode, accent, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CompactFacts(card: ProviderCardUi) {
    val showCredits = card.credits != null && card.provider != Provider.GEMINI
    val showAutoReload = card.provider != Provider.GEMINI
    if (!showCredits && !showAutoReload) return
    Spacer(Modifier.height(10.dp))
    HorizontalDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showCredits) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.credits),
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(card.credits!!.primaryText, fontWeight = FontWeight.SemiBold)
                card.credits.secondaryText?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall)
                }
                card.credits.usedFraction?.let {
                    LinearProgressIndicator(
                        progress = { it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 5.dp),
                    )
                }
            }
        }
        if (showAutoReload) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.auto_reload),
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    text = when (card.autoReload) {
                        AutoReloadStatus.ENABLED -> stringResource(R.string.enabled)
                        AutoReloadStatus.DISABLED -> stringResource(R.string.disabled)
                        AutoReloadStatus.UNKNOWN -> stringResource(R.string.unknown)
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ErrorBlock(
    card: ProviderCardUi,
    onSignIn: (Provider) -> Unit,
    onRetry: () -> Unit,
    onSignOut: (Provider) -> Unit,
) {
    val error = card.error
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.errorContainer,
                RoundedCornerShape(10.dp),
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.ErrorOutline, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = error?.message ?: stringResource(R.string.could_not_load),
                style = MaterialTheme.typography.bodySmall,
            )
            error?.retryAtText?.let {
                Text(
                    text = stringResource(R.string.retrying_at, it),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        TextButton(
            onClick = {
                when {
                    error?.unsupported == true -> onSignOut(card.provider)
                    error?.needsReauth == true -> onSignIn(card.provider)
                    else -> onRetry()
                }
            },
        ) {
            Text(
                when {
                    error?.unsupported == true -> stringResource(R.string.sign_out)
                    error?.needsReauth == true -> stringResource(R.string.sign_in_again)
                    else -> stringResource(R.string.retry)
                },
            )
        }
    }
}

@Composable
private fun LoadingContent() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            text = stringResource(R.string.fetching_usage),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun LimitReachedBlock() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.errorContainer,
                RoundedCornerShape(10.dp),
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.Block,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.limit_reached),
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SignedOutProviders(
    cards: List<ProviderCardUi>,
    onSignIn: (Provider) -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.connect_providers),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            cards.forEachIndexed { index, card ->
                if (index > 0) HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProviderLogo(card.provider, size = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(card.provider.displayName, Modifier.weight(1f))
                    Button(onClick = { onSignIn(card.provider) }) {
                        Text(stringResource(R.string.sign_in))
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun ProviderCardPreview() {
    UsageMonitorTheme(dynamicColor = false) {
        ProviderCard(
            card = previewCard(),
            displayMode = DisplayMode.REMAINING,
            onSignIn = { },
            onRetry = { },
            onSignOut = { },
            onSettings = { },
        )
    }
}

private fun previewCard(): ProviderCardUi {
    val fiveHour = WindowUi(
        id = "5h",
        label = "5-hour",
        usedPercent = 32.0,
        remainingPercent = 68.0,
        displayPercent = 68,
        displayFraction = 0.68f,
        severity = Severity.NORMAL,
        resetsAtEpochSec = null,
        resetText = "Resets in 2h 14m",
        elapsedFraction = 0.55f,
        paceMarkerFraction = 0.45f,
        elapsedPercent = 55,
        onPaceToRunOut = false,
        paceText = null,
    )
    val weekly = WindowUi(
        id = "week",
        label = "Weekly",
        usedPercent = 78.0,
        remainingPercent = 22.0,
        displayPercent = 22,
        displayFraction = 0.22f,
        severity = Severity.CRITICAL,
        resetsAtEpochSec = null,
        resetText = "Resets in 3d 4h",
        elapsedFraction = 0.48f,
        paceMarkerFraction = 0.52f,
        elapsedPercent = 48,
        onPaceToRunOut = true,
        paceText = "At this pace: runs out in ~1d 2h",
    )
    return ProviderCardUi(
        provider = Provider.CLAUDE,
        status = CardStatus.OK,
        accountLabel = "sample@example.com",
        planLabel = "Max",
        tokenOrigin = TokenOrigin.IMPORTED,
        fiveHour = fiveHour,
        weekly = weekly,
        otherWindows = emptyList(),
        primaryWindows = listOf(fiveHour, weekly),
        secondaryWindows = emptyList(),
        credits = CreditsUi("$6.32 of $100.00", "Extra usage on", 0.063f),
        autoReload = AutoReloadStatus.ENABLED,
        limitReached = false,
        error = null,
        fetchedAtEpochSec = null,
        fetchedAgoText = "Updated 2m ago",
    )
}
