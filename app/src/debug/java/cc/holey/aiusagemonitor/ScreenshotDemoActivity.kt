package cc.holey.aiusagemonitor

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import cc.holey.aiusagemonitor.data.AppLanguage
import cc.holey.aiusagemonitor.data.AppTheme
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.AppTopBar
import cc.holey.aiusagemonitor.ui.HistoryRange
import cc.holey.aiusagemonitor.ui.ResourceUsageText
import cc.holey.aiusagemonitor.ui.UsageText
import cc.holey.aiusagemonitor.ui.dashboard.DashboardScreen
import cc.holey.aiusagemonitor.ui.history.HistorySheet
import cc.holey.aiusagemonitor.ui.settings.ProviderAlertDialog
import cc.holey.aiusagemonitor.ui.settings.SettingsSheet
import cc.holey.aiusagemonitor.ui.settings.WidgetSettingsDialog
import cc.holey.aiusagemonitor.ui.theme.UsageMonitorTheme
import cc.holey.aiusagemonitor.ui.theme.providerAccent
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Debug-only ADB entry point for deterministic screenshot scenarios. It renders the real screens with
 * [DemoFixtures] in the isolated `:screenshot` process and never touches the user's settings, tokens, or history.
 *
 * `am start -n cc.holey.aiusagemonitor/.ScreenshotDemoActivity --es scenario dashboard --es locale en-US`
 */
class ScreenshotDemoActivity : ComponentActivity() {
    companion object {
        const val TAG = "ScreenshotDemo"
        val SCENARIOS = listOf("dashboard", "history", "card-settings", "settings", "widget-settings", "dark-theme")
        private val LOCALES = mapOf("en-US" to AppLanguage.EN_US, "zh-TW" to AppLanguage.ZH_TW)

        /** Locale tag and dark flag applied in [attachBaseContext]; process-local, so a force-stop resets it. */
        @Volatile private var applied: Pair<String, Boolean>? = null
    }

    override fun attachBaseContext(newBase: Context) {
        val (tag, dark) = applied ?: return super.attachBaseContext(newBase)
        val configuration = Configuration(newBase.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(tag))
            val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scenario = intent.getStringExtra("scenario")
        val tag = intent.getStringExtra("locale")
        require(scenario in SCENARIOS) { "Unsupported screenshot scenario: $scenario".also { Log.e(TAG, it) } }
        val language = requireNotNull(LOCALES[tag]) { "Unsupported screenshot locale: $tag".also { Log.e(TAG, it) } }
        val wanted = tag!! to (scenario == "dark-theme")
        if (applied != wanted) {
            // Resources are fixed at attach time, so apply the requested locale and theme by recreating once.
            applied = wanted
            recreate()
            return
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val settings = DemoFixtures.settings(language, if (wanted.second) AppTheme.DARK else AppTheme.LIGHT)
        enableEdgeToEdge()
        val text = ResourceUsageText(this, language)
        setContent { Demo(scenario!!, settings, locale, text) }
    }

    @Composable
    private fun Demo(scenario: String, settings: Settings, locale: Locale, text: UsageText) {
        val dashboard = DemoFixtures.dashboard(settings, locale, text)
        // Brand colors rather than wallpaper-based dynamic color, so captures do not depend on the emulator.
        UsageMonitorTheme(dynamicColor = false) {
            Scaffold(topBar = { AppTopBar(onRefresh = {}, onSettings = {}) }) { padding ->
                DashboardScreen(
                    state = dashboard,
                    contentPadding = padding,
                    onRefresh = {},
                    onDisplayModeChange = {},
                    onSignIn = {},
                    onSignOut = {},
                )
            }
            when (scenario) {
                "history" -> HistorySheet(
                    provider = Provider.CLAUDE,
                    state = DemoFixtures.history(settings, locale, text),
                    range = HistoryRange.DAY,
                    accent = providerAccent(Provider.CLAUDE, settings.providerColors[Provider.CLAUDE]),
                    onRangeChange = {},
                    onDismiss = {},
                )
                "card-settings" -> ProviderAlertDialog(
                    provider = Provider.CLAUDE,
                    alert = settings.providerAlerts.getValue(Provider.CLAUDE),
                    accentArgb = settings.providerColors[Provider.CLAUDE],
                    onChange = {},
                    onAccentChange = {},
                    foregroundSeconds = settings.foregroundSeconds(Provider.CLAUDE),
                    foregroundChoices = Settings.FOREGROUND_CHOICES,
                    onForegroundChange = {},
                    onDismiss = {},
                )
                "settings" -> SettingsSheet(
                    state = DemoFixtures.settingsUi(settings),
                    cards = dashboard.cards,
                    onDismiss = {},
                    onDisplayModeChange = {},
                    onLanguageChange = {},
                    onThemeChange = {},
                    onDateTimeFormatChange = {},
                    onWidgetSettings = {},
                    onBackgroundIntervalChange = {},
                    onLowUsageAlertChange = {},
                    onThresholdChange = {},
                    onResetAlertChange = {},
                    onSignIn = {},
                    onSignOut = {},
                    onReorder = {},
                    onAddWidget = {},
                    onStatusNotificationChange = {},
                )
                "widget-settings" -> WidgetSettingsDialog(
                    mode = settings.widgetMode,
                    providers = settings.widgetProviders,
                    onModeChange = {},
                    onProviderChange = { _, _ -> },
                    onDismiss = {},
                    providerColors = settings.providerColors,
                )
            }
            LaunchedEffect(scenario) {
                // Bottom sheets open in their own window, so readiness is reported through logcat once the
                // opening animation has settled rather than through the accessibility tree.
                delay(1500)
                Log.i(TAG, "screenshot-ready:$scenario")
            }
        }
    }
}
