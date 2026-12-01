@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cc.holey.aiusagemonitor.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.MainActivity
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.dashboard.DashboardScreen
import cc.holey.aiusagemonitor.ui.history.HistorySheet
import cc.holey.aiusagemonitor.ui.theme.providerAccent
import cc.holey.aiusagemonitor.ui.components.CardOrderDialog
import cc.holey.aiusagemonitor.ui.settings.SettingsSheet
import cc.holey.aiusagemonitor.ui.settings.ProviderAlertDialog
import cc.holey.aiusagemonitor.ui.settings.WidgetSettingsDialog
import cc.holey.aiusagemonitor.ui.signin.SignInSheet
import cc.holey.aiusagemonitor.ui.theme.UsageMonitorTheme

@Composable
fun AppRoot(vm: MainViewModel) {
    val dashboard by vm.dashboard.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val signIn by vm.signIn.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val openWidgetSettings = remember {
        val activity = context as? Activity
        val requested = activity?.intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_WIDGET_SETTINGS, false) == true
        activity?.intent?.removeExtra(MainActivity.EXTRA_OPEN_WIDGET_SETTINGS)
        requested
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var settingsVisible by rememberSaveable { mutableStateOf(false) }
    var cardOrderVisible by rememberSaveable { mutableStateOf(false) }
    var requestedProvider by rememberSaveable { mutableStateOf<Provider?>(null) }
    var alertProvider by rememberSaveable { mutableStateOf<Provider?>(null) }
    var historyProvider by rememberSaveable { mutableStateOf<Provider?>(null) }
    var historyRange by rememberSaveable { mutableStateOf(HistoryRange.DAY) }
    var widgetSettingsVisible by rememberSaveable { mutableStateOf(openWidgetSettings) }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) vm.onNotificationPermissionGranted() }

    fun requestNotificationPermission() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun startSignIn(provider: Provider) {
        requestedProvider = provider
        vm.beginSignIn(provider)
    }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is UiEvent.OpenUrl -> openInBrowser(context, event.url)
                is UiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is UiEvent.SignedIn -> {
                    requestedProvider = null
                    requestNotificationPermission()
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.signed_in_to, event.provider.displayName),
                    )
                }
            }
        }
    }

    UsageMonitorTheme {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = { AppTopBar(onRefresh = vm::refresh, onSettings = { settingsVisible = true }) },
        ) { contentPadding ->
            DashboardScreen(
                state = dashboard,
                contentPadding = contentPadding,
                onRefresh = vm::refresh,
                onDisplayModeChange = vm::setDisplayMode,
                onSignIn = ::startSignIn,
                onSignOut = vm::signOut,
                onReorder = { cardOrderVisible = true },
                onProviderSettings = { alertProvider = it },
                onProviderHistory = { historyProvider = it },
            )
        }

        val sheetProvider = signIn.providerOrNull() ?: requestedProvider
        if (sheetProvider != null) {
            SignInSheet(
                state = signIn,
                provider = sheetProvider,
                importFileHint = vm.importFileHint(sheetProvider),
                importRotatesTokens = vm.importRotatesTokens(sheetProvider),
                onDismiss = {
                    vm.cancelSignIn()
                    requestedProvider = null
                },
                onSubmit = vm::submitSignInInput,
                onRetry = vm::beginSignIn,
                onUseBrowserRedirect = vm::beginBrowserSignIn,
                onOpenBrowser = { openInBrowser(context, it) },
                onImport = vm::importCredentials,
                accentArgb = settings.settings.providerColors[sheetProvider],
            )
        }

        if (settingsVisible) {
            SettingsSheet(
                state = settings,
                cards = dashboard.cards,
                onDismiss = { settingsVisible = false },
                onDisplayModeChange = vm::setDisplayMode,
                onLanguageChange = {
                    vm.setLanguage(it)
                    (context as? Activity)?.recreate()
                },
                onThemeChange = {
                    vm.setTheme(it)
                    (context as? Activity)?.recreate()
                },
                onDateTimeFormatChange = vm::setDateTimeFormat,
                onWidgetSettings = {
                    settingsVisible = false
                    widgetSettingsVisible = true
                },
                onBackgroundIntervalChange = vm::setBackgroundRefreshMinutes,
                onLowUsageAlertChange = {
                    vm.setLowUsageAlert(it)
                    if (it) requestNotificationPermission()
                },
                onThresholdChange = vm::setLowUsageThreshold,
                onResetAlertChange = {
                    vm.setResetAlert(it)
                    if (it) requestNotificationPermission()
                },
                onSignIn = {
                    settingsVisible = false
                    startSignIn(it)
                },
                onSignOut = vm::signOut,
                onReorder = {
                    settingsVisible = false
                    cardOrderVisible = true
                },
                onAddWidget = vm::addHomeScreenWidget,
                onStatusNotificationChange = {
                    vm.setStatusNotification(it)
                    if (it) requestNotificationPermission()
                },
            )
        }
        if (cardOrderVisible) {
            CardOrderDialog(
                providers = settings.settings.providerOrder,
                onMove = vm::moveProvider,
                onDismiss = { cardOrderVisible = false },
            )
        }
        alertProvider?.let { provider ->
            val alert = settings.settings.providerAlerts.getValue(provider)
            ProviderAlertDialog(
                provider = provider,
                alert = alert,
                accentArgb = settings.settings.providerColors[provider],
                onAccentChange = { vm.setProviderColor(provider, it) },
                foregroundSeconds = settings.settings.foregroundSeconds(provider),
                foregroundChoices = settings.foregroundChoicesSec,
                onForegroundChange = { vm.setProviderForegroundSeconds(provider, it) },
                onChange = {
                    vm.setProviderAlert(provider, it)
                    if (it.lowUsageAlertEnabled || it.resetAlertEnabled) requestNotificationPermission()
                },
                onDismiss = { alertProvider = null },
            )
        }
        historyProvider?.let { provider ->
            val history = remember(provider, historyRange) { vm.history(provider, historyRange) }
            val historyState by history.collectAsStateWithLifecycle(initialValue = null)
            HistorySheet(
                provider = provider,
                state = historyState?.takeIf { it.provider == provider && it.range == historyRange },
                range = historyRange,
                accent = providerAccent(provider, settings.settings.providerColors[provider]),
                onRangeChange = { historyRange = it },
                onDismiss = { historyProvider = null },
            )
        }
        if (widgetSettingsVisible) {
            WidgetSettingsDialog(
                mode = settings.settings.widgetMode,
                providers = settings.settings.widgetProviders,
                onModeChange = vm::setWidgetMode,
                onProviderChange = vm::setWidgetProvider,
                onDismiss = { widgetSettingsVisible = false },
                providerColors = settings.settings.providerColors,
            )
        }
    }
}

/** The dashboard's top app bar; also used by the debug screenshot demo so captures match the real screen. */
@Composable
fun AppTopBar(onRefresh: () -> Unit, onSettings: () -> Unit) {
    TopAppBar(
        title = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        actions = {
            IconButton(onClick = onRefresh, modifier = Modifier.padding(end = 2.dp)) {
                Icon(Icons.Default.Refresh, stringResource(R.string.refresh))
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Default.Settings, stringResource(R.string.settings))
            }
        },
    )
}

private fun SignInState.providerOrNull(): Provider? = when (this) {
    is SignInState.AwaitingBrowser -> provider
    is SignInState.AwaitingDeviceCode -> provider
    is SignInState.Exchanging -> provider
    is SignInState.Failed -> provider
    SignInState.Idle -> null
}
