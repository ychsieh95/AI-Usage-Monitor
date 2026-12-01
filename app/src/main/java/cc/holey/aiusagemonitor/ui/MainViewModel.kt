package cc.holey.aiusagemonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cc.holey.aiusagemonitor.AppGraph
import cc.holey.aiusagemonitor.auth.CodexOAuth
import cc.holey.aiusagemonitor.auth.CredentialImport
import cc.holey.aiusagemonitor.auth.GeminiOAuth
import cc.holey.aiusagemonitor.auth.GrokOAuth
import cc.holey.aiusagemonitor.auth.OAuthCallback
import cc.holey.aiusagemonitor.auth.OAuthTokens
import cc.holey.aiusagemonitor.auth.Pkce
import cc.holey.aiusagemonitor.auth.withLoopback
import cc.holey.aiusagemonitor.data.DateTimeFormat
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.AppLanguage
import cc.holey.aiusagemonitor.data.AppTheme
import cc.holey.aiusagemonitor.data.ProviderAlertSettings
import cc.holey.aiusagemonitor.data.WidgetMode
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderOrder
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.ui.notification.StatusNotification
import cc.holey.aiusagemonitor.ui.widget.UsageWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.BindException
import androidx.annotation.StringRes
import java.net.UnknownHostException

/**
 * The only entry point for UI code.
 *
 * State:   [dashboard], [settings], [signIn], [history] (per provider, on demand)
 * Events:  [events] (collect once in the root composable: open URLs, show snackbars)
 * Actions: [refresh], [beginSignIn], [submitSignInInput], [cancelSignIn], [importCredentials],
 *          [signOut], [updateSettings] and the setters below it.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val repo = graph.repository

    private val now = MutableStateFlow(nowSec())
    private val _signIn = MutableStateFlow<SignInState>(SignInState.Idle)
    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    private var signInJob: Job? = null
    private var pendingPkce: Pkce? = null
    private var pendingRedirect: String? = null

    val signIn: StateFlow<SignInState> = _signIn.asStateFlow()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    val dashboard: StateFlow<DashboardUiState> =
        combine(repo.snapshot, repo.refreshing, graph.settingsStore.settings, now) { snap, refreshing, settings, t ->
            val cards = settings.providerOrder.map { p -> UsageFormat.card(snap[p], repo.tokenOrigin(p), settings, t, text = usageText(settings)) }
            DashboardUiState(
                cards = cards,
                isRefreshing = refreshing,
                lastUpdatedEpochSec = cards.mapNotNull { it.fetchedAtEpochSec }.maxOrNull(),
                nowEpochSec = t,
                displayMode = settings.displayMode,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, initialDashboard())

    val settings: StateFlow<SettingsUiState> =
        graph.settingsStore.settings.map { SettingsUiState(it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState(graph.settingsStore.settings.value))

    init {
        viewModelScope.launch {
            while (isActive) { delay(15_000); now.value = nowSec() }
        }
    }

    // ---- Usage ----

    /** Pull-to-refresh / refresh button. */
    fun refresh() {
        viewModelScope.launch { repo.refresh(force = true) }
    }

    /** Usage history for the card's history sheet; follows new records, the display mode and the clock. */
    fun history(provider: Provider, range: HistoryRange): Flow<UsageHistoryUi> =
        combine(repo.history, graph.settingsStore.settings, now) { history, settings, t ->
            UsageFormat.history(provider, history[provider].orEmpty(), settings, range, t, text = usageText(settings))
        }

    // ---- Sign-in ----

    /** How a browser-redirect provider finishes sign-in. [port] 0 = any free port. */
    private class LoopbackSpec(
        val port: Int,
        val path: String,
        val redirectUri: (Int) -> String,
        val authorizeUrl: suspend (Pkce, String) -> String,
        val exchange: suspend (callbackUrl: String, Pkce, redirectUri: String) -> OAuthTokens,
    )

    private fun loopbackSpec(p: Provider): LoopbackSpec? = when (p) {
        Provider.CLAUDE -> null
        Provider.CODEX -> LoopbackSpec(
            CodexOAuth.CALLBACK_PORT, "/auth/callback", { CodexOAuth.REDIRECT_URI },
            { pkce, _ -> graph.codexOAuth.authorizeUrl(pkce) },
            { url, pkce, _ -> graph.codexOAuth.exchange(graph.codexOAuth.parseCallback(url, pkce), pkce) },
        )
        Provider.GEMINI -> LoopbackSpec(
            0, GeminiOAuth.CALLBACK_PATH, GeminiOAuth::redirectUri,
            { pkce, redirect -> graph.geminiOAuth.authorizeUrl(pkce, redirect) },
            { url, pkce, redirect -> graph.geminiOAuth.exchange(OAuthCallback.code(url, pkce), pkce, redirect) },
        )
        Provider.GROK -> LoopbackSpec(
            0, GrokOAuth.CALLBACK_PATH, GrokOAuth::redirectUri,
            { pkce, redirect -> graph.grokOAuth.authorizeUrl(pkce, redirect) },
            { url, pkce, redirect -> graph.grokOAuth.exchange(OAuthCallback.code(url, pkce), pkce, redirect) },
        )
    }

    /** Starts the recommended sign-in for [provider] (Codex: device code; others: browser). */
    fun beginSignIn(provider: Provider) {
        if (provider == Provider.CODEX) beginDeviceCodeSignIn(provider) else beginBrowserSignIn(provider)
    }

    private fun beginDeviceCodeSignIn(provider: Provider) {
        cancelSignIn()
        _signIn.value = SignInState.Exchanging(provider)
        signInJob = viewModelScope.launch {
            try {
                val code = graph.codexOAuth.requestDeviceCode()
                _signIn.value = SignInState.AwaitingDeviceCode(
                    provider, code.verificationUrl, code.userCode,
                    expiresAtEpochSec = nowSec() + CodexOAuth.DEVICE_CODE_TTL_MS / 1000,
                )
                val tokens = graph.codexOAuth.completeDeviceCode(code)
                _signIn.value = SignInState.Exchanging(provider)
                runSignIn(provider) { tokens }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _signIn.value = SignInState.Failed(provider, signInErrorMessage(e))
            }
        }
    }

    /** Browser redirect sign-in (localhost callback, with paste fallback). Secondary option for Codex. */
    fun beginBrowserSignIn(provider: Provider) {
        cancelSignIn()
        val pkce = Pkce.create().also { pendingPkce = it }
        val spec = loopbackSpec(provider)
        if (spec == null) {
            // Claude: copy-the-code flow, no listener.
            val url = graph.claudeOAuth.authorizeUrl(pkce)
            _signIn.value = SignInState.AwaitingBrowser(
                provider, url, pasteRequired = true,
                pasteHint = string(R.string.paste_hint_claude),
            )
            _events.tryEmit(UiEvent.OpenUrl(url))
            return
        }
        signInJob = viewModelScope.launch {
            var url: String? = null
            try {
                val callback = withLoopback(spec.port, spec.path) { server ->
                    val redirect = spec.redirectUri(server.port).also { pendingRedirect = it }
                    url = spec.authorizeUrl(pkce, redirect)
                    _signIn.value = SignInState.AwaitingBrowser(
                        provider, url!!, pasteRequired = false,
                        pasteHint = string(R.string.paste_hint_auto),
                    )
                    _events.tryEmit(UiEvent.OpenUrl(url!!))
                    server.awaitCallback(timeoutMs = 10 * 60_000L)
                }
                completeLoopback(provider, callback, pkce)
            } catch (e: BindException) {
                // Fixed port taken (e.g. another app): still usable via manual paste.
                val redirect = spec.redirectUri(spec.port).also { pendingRedirect = it }
                val fallbackUrl = spec.authorizeUrl(pkce, redirect)
                _signIn.value = SignInState.AwaitingBrowser(
                    provider, fallbackUrl, pasteRequired = true,
                    pasteHint = string(R.string.paste_hint_redirect),
                )
                _events.tryEmit(UiEvent.OpenUrl(fallbackUrl))
            } catch (e: TimeoutCancellationException) {
                _signIn.value = SignInState.Failed(provider, string(R.string.sign_in_timed_out))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_signIn.value !is SignInState.Exchanging) {
                    _signIn.value = SignInState.Failed(provider, signInErrorMessage(e))
                }
            }
        }
    }

    /** Claude: the pasted `code#state`. Others: the pasted callback URL (fallback). */
    fun submitSignInInput(text: String) {
        val state = _signIn.value as? SignInState.AwaitingBrowser ?: return
        val pkce = pendingPkce ?: return
        if (state.provider == Provider.CLAUDE) {
            _signIn.value = SignInState.Exchanging(Provider.CLAUDE)
            viewModelScope.launch { runSignIn(Provider.CLAUDE) { graph.claudeOAuth.exchange(text, pkce) } }
        } else {
            signInJob?.cancel()
            viewModelScope.launch { completeLoopback(state.provider, text, pkce) }
        }
    }

    private suspend fun completeLoopback(provider: Provider, callbackUrl: String, pkce: Pkce) {
        val spec = loopbackSpec(provider) ?: return
        val redirect = pendingRedirect ?: spec.redirectUri(spec.port)
        _signIn.value = SignInState.Exchanging(provider)
        runSignIn(provider) { spec.exchange(callbackUrl, pkce, redirect) }
    }

    private suspend fun runSignIn(provider: Provider, obtain: suspend () -> OAuthTokens) {
        try {
            val tokens = obtain()
            pendingPkce = null
            pendingRedirect = null
            _signIn.value = SignInState.Idle
            _events.tryEmit(UiEvent.SignedIn(provider))
            repo.onSignedIn(provider, tokens)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _signIn.value = SignInState.Failed(provider, signInErrorMessage(e))
        }
    }

    fun cancelSignIn() {
        signInJob?.cancel(); signInJob = null
        pendingPkce = null
        pendingRedirect = null
        _signIn.value = SignInState.Idle
    }

    /**
     * Advanced: paste the desktop CLI credentials file — see [importFileHint].
     * Warn the user first: this shares the desktop session, and for providers that rotate
     * refresh tokens ([importRotatesTokens]) it may sign out the desktop CLI (or vice-versa).
     */
    fun importCredentials(provider: Provider, json: String) {
        try {
            val tokens = when (provider) {
                Provider.CLAUDE -> CredentialImport.claude(json)
                Provider.CODEX -> CredentialImport.codex(json, graph.codexOAuth)
                Provider.GEMINI -> CredentialImport.gemini(json)
                Provider.GROK -> CredentialImport.grok(json, graph.grokOAuth)
            }
            cancelSignIn()
            _events.tryEmit(UiEvent.SignedIn(provider))
            viewModelScope.launch { repo.onSignedIn(provider, tokens) }
        } catch (e: IllegalArgumentException) {
            _events.tryEmit(UiEvent.Message(e.message?.let { usageText().message(it) } ?: string(R.string.import_failed)))
        }
    }

    /** Which desktop file to paste for [importCredentials]. */
    fun importFileHint(provider: Provider): String = when (provider) {
        Provider.CLAUDE -> "~/.claude/.credentials.json"
        Provider.CODEX -> "~/.codex/auth.json"
        Provider.GEMINI -> "~/.gemini/oauth_creds.json"
        Provider.GROK -> "~/.grok/auth.json"
    }

    /** False for Gemini: Google keeps the refresh token, so importing won't sign the desktop out. */
    fun importRotatesTokens(provider: Provider): Boolean = provider != Provider.GEMINI

    fun signOut(provider: Provider) {
        viewModelScope.launch { repo.signOut(provider) }
    }

    // ---- Settings ----

    fun updateSettings(transform: (Settings) -> Settings) = graph.settingsStore.update(transform)
    fun setDisplayMode(mode: DisplayMode) = updateSettings { it.copy(displayMode = mode) }
    fun setProviderForegroundSeconds(provider: Provider, sec: Int) = updateSettings {
        it.copy(providerForegroundSeconds = it.providerForegroundSeconds + (provider to sec))
    }
    fun setBackgroundRefreshMinutes(min: Int) = updateSettings { it.copy(backgroundRefreshMinutes = min) }
    fun setLowUsageAlert(enabled: Boolean) = updateSettings { it.copy(lowUsageAlertEnabled = enabled) }
    fun setLowUsageThreshold(percent: Int) = updateSettings { it.copy(lowUsageThresholdPercent = percent) }
    fun setResetAlert(enabled: Boolean) = updateSettings { it.copy(resetAlertEnabled = enabled) }
    fun setLanguage(language: AppLanguage) = updateSettings { it.copy(language = language) }
    fun setTheme(theme: AppTheme) = updateSettings { it.copy(theme = theme) }
    fun setDateTimeFormat(format: DateTimeFormat) = updateSettings { it.copy(dateTimeFormat = format) }
    fun setStatusNotification(enabled: Boolean) = updateSettings { it.copy(statusNotificationEnabled = enabled) }
    /** Posts the always-on notification once Android grants permission after the setting was turned on. */
    fun onNotificationPermissionGranted() = StatusNotification.update(graph.appContext)
    fun setWidgetMode(mode: WidgetMode) = updateSettings { it.copy(widgetMode = mode) }
    fun setWidgetOpacity(percent: Int) = updateSettings { it.copy(widgetOpacityPercent = percent) }
    fun setWidgetProvider(provider: Provider, shown: Boolean) = updateSettings {
        it.copy(widgetProviders = if (shown) it.widgetProviders + provider else it.widgetProviders - provider)
    }
    fun setProviderAlert(provider: Provider, alert: ProviderAlertSettings) = updateSettings {
        it.copy(providerAlerts = it.providerAlerts + (provider to alert))
    }
    /** [argb] is 0xAARRGGBB, or null to restore the provider's default card color. */
    fun setProviderColor(provider: Provider, argb: Long?) = updateSettings {
        it.copy(providerColors = if (argb == null) it.providerColors - provider else it.providerColors + (provider to argb))
    }
    fun moveProvider(provider: Provider, direction: Int) = updateSettings {
        it.copy(providerOrder = ProviderOrder.move(it.providerOrder, provider, direction))
    }

    fun addHomeScreenWidget() {
        viewModelScope.launch {
            if (!UsageWidgetUpdater.requestPin(graph.appContext)) {
                _events.emit(UiEvent.Message(graph.appContext.getString(R.string.widget_pin_unavailable)))
            }
        }
    }

    private fun initialDashboard(): DashboardUiState {
        val s = graph.settingsStore.settings.value
        val snap = repo.snapshot.value
        val t = nowSec()
        val cards = s.providerOrder.map { UsageFormat.card(snap[it], repo.tokenOrigin(it), s, t, text = usageText(s)) }
        return DashboardUiState(
            cards = cards,
            isRefreshing = false,
            lastUpdatedEpochSec = cards.mapNotNull { it.fetchedAtEpochSec }.maxOrNull(),
            nowEpochSec = t,
            displayMode = s.displayMode,
        )
    }

    private fun nowSec() = System.currentTimeMillis() / 1000

    /** Generated text in the app's chosen language, which can differ from the application context's locale. */
    private fun usageText(settings: Settings = graph.settingsStore.settings.value): UsageText =
        ResourceUsageText(graph.appContext, settings.language)

    private fun string(@StringRes id: Int): String =
        localizedContext(graph.appContext, graph.settingsStore.settings.value.language).getString(id)

    private fun signInErrorMessage(error: Exception): String = when {
        error.hasCause<UnknownHostException>() ->
            string(R.string.sign_in_unreachable_openai)
        else -> error.message?.let { usageText().message(it) } ?: string(R.string.sign_in_failed)
    }

    private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean {
        var current: Throwable? = this
        while (current != null) {
            if (current is T) return true
            current = current.cause
        }
        return false
    }
}
