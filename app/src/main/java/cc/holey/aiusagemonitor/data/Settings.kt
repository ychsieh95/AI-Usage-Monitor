package cc.holey.aiusagemonitor.data

import android.content.Context
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DisplayMode { REMAINING, USED }
/** [tag] is null for [SYSTEM], which keeps the device locale. */
enum class AppLanguage(val tag: String?) { SYSTEM(null), EN_US("en-US"), ZH_TW("zh-TW") }
enum class AppTheme { SYSTEM, LIGHT, DARK }
enum class WidgetMode { TEXT, PROGRESS_BAR }
/**
 * How dates and times are shown. [dateTimePattern]/[timePattern] are java.time patterns; null (SYSTEM) means the
 * device locale's short style.
 */
enum class DateTimeFormat(val dateTimePattern: String?, val timePattern: String?) {
    SYSTEM(null, null),
    YMD_SLASH("yyyy/MM/dd HH:mm", "HH:mm"),
    YMD_DASH("yyyy-MM-dd HH:mm", "HH:mm"),
    DMY("dd/MM/yyyy HH:mm", "HH:mm"),
    MDY_12H("MM/dd/yyyy h:mm a", "h:mm a"),
}

data class ProviderAlertSettings(
    val lowUsageAlertEnabled: Boolean = true,
    val lowUsageThresholdPercent: Int = 20,
    val resetAlertEnabled: Boolean = true,
)

data class Settings(
    /** WorkManager period; 0 disables background refresh. WorkManager's minimum is 15. */
    val backgroundRefreshMinutes: Int = 30,
    val lowUsageAlertEnabled: Boolean = true,
    /** Alert when *remaining* drops to or below this percent. */
    val lowUsageThresholdPercent: Int = 20,
    val resetAlertEnabled: Boolean = true,
    val displayMode: DisplayMode = DisplayMode.REMAINING,
    val providerOrder: List<Provider> = Provider.entries.toList(),
    val language: AppLanguage = AppLanguage.SYSTEM,
    val theme: AppTheme = AppTheme.SYSTEM,
    val widgetMode: WidgetMode = WidgetMode.TEXT,
    val widgetOpacityPercent: Int = 92,
    val widgetProviders: Set<Provider> = Provider.entries.toSet(),
    val providerAlerts: Map<Provider, ProviderAlertSettings> = emptyMap(),
    /** Card accent overrides as 0xAARRGGBB; a provider without an entry uses its default accent. */
    val providerColors: Map<Provider, Long> = emptyMap(),
    /** Poll interval per provider while the app is visible. Missing entries use [DEFAULT_FOREGROUND_SECONDS]. */
    val providerForegroundSeconds: Map<Provider, Int> = emptyMap(),
    val dateTimeFormat: DateTimeFormat = DateTimeFormat.YMD_SLASH,
    /** Pinned, ongoing notification listing every signed-in provider's primary limits; updated on each refresh. */
    val statusNotificationEnabled: Boolean = false,
) {
    fun foregroundSeconds(provider: Provider): Int = providerForegroundSeconds[provider] ?: DEFAULT_FOREGROUND_SECONDS

    companion object {
        val FOREGROUND_CHOICES = listOf(30, 60, 120, 300, 600, 900)
        /** 60 s polling tripped Claude's usage endpoint rate limit (HTTP 429), so the default is gentler. */
        const val DEFAULT_FOREGROUND_SECONDS = 120
        /** Choices at or below this are shown with a rate-limit warning. */
        const val FAST_FOREGROUND_SECONDS = 60
        val BACKGROUND_CHOICES = listOf(0, 15, 30, 60, 180)
        val THRESHOLD_RANGE = 5..50
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun update(transform: (Settings) -> Settings) {
        val next = sanitize(transform(_settings.value))
        prefs.edit()
            .putInt("bg", next.backgroundRefreshMinutes)
            .putBoolean("low", next.lowUsageAlertEnabled)
            .putInt("threshold", next.lowUsageThresholdPercent)
            .putBoolean("reset", next.resetAlertEnabled)
            .putString("display", next.displayMode.name)
            .putString("provider_order", next.providerOrder.joinToString(",") { it.name })
            .putString("language", next.language.name)
            .putString("theme", next.theme.name)
            .putString("datetime_format", next.dateTimeFormat.name)
            .putString("widget_mode", next.widgetMode.name)
            .putInt("widget_opacity", next.widgetOpacityPercent)
            .putStringSet("widget_providers", next.widgetProviders.map { it.name }.toSet())
            .putString("provider_alerts", encodeAlerts(next.providerAlerts))
            .putString("provider_colors", encodeColors(next.providerColors))
            .putString("provider_fg", next.providerForegroundSeconds.entries.joinToString(";") { "${it.key.name},${it.value}" })
            .putBoolean("status_notification", next.statusNotificationEnabled)
            .apply()
        _settings.value = next
    }

    private fun read(): Settings {
        val d = Settings()
        val legacyLowEnabled = prefs.getBoolean("low", d.lowUsageAlertEnabled)
        val legacyThreshold = prefs.getInt("threshold", d.lowUsageThresholdPercent)
        val legacyResetEnabled = prefs.getBoolean("reset", d.resetAlertEnabled)
        val legacyAlert = ProviderAlertSettings(legacyLowEnabled, legacyThreshold, legacyResetEnabled)
        return sanitize(
            Settings(
                backgroundRefreshMinutes = prefs.getInt("bg", d.backgroundRefreshMinutes),
                lowUsageAlertEnabled = true,
                lowUsageThresholdPercent = legacyThreshold,
                resetAlertEnabled = true,
                displayMode = prefs.getString("display", null)?.let { runCatching { DisplayMode.valueOf(it) }.getOrNull() } ?: d.displayMode,
                providerOrder = ProviderOrder.decode(prefs.getString("provider_order", null)),
                language = enumValue(prefs.getString("language", null), d.language),
                theme = enumValue(prefs.getString("theme", null), d.theme),
                dateTimeFormat = enumValue(prefs.getString("datetime_format", null), d.dateTimeFormat),
                widgetMode = enumValue(prefs.getString("widget_mode", null), d.widgetMode),
                widgetOpacityPercent = prefs.getInt("widget_opacity", d.widgetOpacityPercent),
                widgetProviders = prefs.getStringSet("widget_providers", null)
                    ?.mapNotNull { name -> Provider.entries.find { it.name == name } }?.toSet()
                    ?: d.widgetProviders,
                providerAlerts = decodeAlerts(prefs.getString("provider_alerts", null), legacyAlert),
                providerColors = decodeColors(prefs.getString("provider_colors", null)),
                providerForegroundSeconds = decodeForeground(prefs.getString("provider_fg", null), prefs.getInt("fg", 0)),
                statusNotificationEnabled = prefs.getBoolean("status_notification", d.statusNotificationEnabled),
            )
        )
    }

    private fun sanitize(s: Settings) = s.copy(
        providerOrder = ProviderOrder.normalize(s.providerOrder),
        providerForegroundSeconds = s.providerForegroundSeconds.mapValues { (_, sec) -> sec.coerceIn(30, 3600) },
        backgroundRefreshMinutes = if (s.backgroundRefreshMinutes <= 0) 0 else s.backgroundRefreshMinutes.coerceAtLeast(15),
        lowUsageThresholdPercent = s.lowUsageThresholdPercent.coerceIn(Settings.THRESHOLD_RANGE),
        widgetProviders = s.widgetProviders.intersect(Provider.entries.toSet()),
        widgetOpacityPercent = s.widgetOpacityPercent.coerceIn(0, 100),
        providerAlerts = Provider.entries.associateWith { provider ->
            (s.providerAlerts[provider] ?: ProviderAlertSettings()).copy(
                lowUsageThresholdPercent = (s.providerAlerts[provider]?.lowUsageThresholdPercent ?: 20)
                    .coerceIn(Settings.THRESHOLD_RANGE),
            )
        },
        // Force full opacity so a stored value is always a usable accent.
        providerColors = s.providerColors.mapValues { (_, argb) -> (argb and 0xFFFFFF) or 0xFF000000 },
    )

    private inline fun <reified T : Enum<T>> enumValue(value: String?, fallback: T): T =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback

    private fun encodeAlerts(alerts: Map<Provider, ProviderAlertSettings>): String =
        Provider.entries.joinToString(";") { provider ->
            val alert = alerts[provider] ?: ProviderAlertSettings()
            "${provider.name},${alert.lowUsageAlertEnabled},${alert.lowUsageThresholdPercent},${alert.resetAlertEnabled}"
        }

    private fun decodeAlerts(value: String?, legacy: ProviderAlertSettings): Map<Provider, ProviderAlertSettings> {
        if (value == null) {
            return Provider.entries.associateWith { legacy }
        }
        val decoded = value.split(';').mapNotNull { item ->
            val fields = item.split(',')
            val provider = Provider.entries.find { it.name == fields.getOrNull(0) } ?: return@mapNotNull null
            provider to ProviderAlertSettings(
                fields.getOrNull(1)?.toBooleanStrictOrNull() ?: true,
                fields.getOrNull(2)?.toIntOrNull() ?: 20,
                fields.getOrNull(3)?.toBooleanStrictOrNull() ?: true,
            )
        }.toMap()
        return Provider.entries.associateWith { decoded[it] ?: ProviderAlertSettings() }
    }

    /**
     * Per-provider intervals. Before they existed there was one global "fg" value that defaulted to 60 s; carry it
     * over only when the user had picked something else, so old installs move to the new 120 s default.
     */
    private fun decodeForeground(value: String?, legacy: Int): Map<Provider, Int> {
        if (value == null) {
            return if (legacy > 0 && legacy != 60) Provider.entries.associateWith { legacy } else emptyMap()
        }
        return value.split(';').mapNotNull { item ->
            val fields = item.split(',')
            val provider = Provider.entries.find { it.name == fields.getOrNull(0) } ?: return@mapNotNull null
            val sec = fields.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            provider to sec
        }.toMap()
    }

    private fun encodeColors(colors: Map<Provider, Long>): String =
        colors.entries.joinToString(";") { (provider, argb) -> "${provider.name},${argb.toString(16)}" }

    private fun decodeColors(value: String?): Map<Provider, Long> =
        value.orEmpty().split(';').mapNotNull { item ->
            val fields = item.split(',')
            val provider = Provider.entries.find { it.name == fields.getOrNull(0) } ?: return@mapNotNull null
            val argb = fields.getOrNull(1)?.toLongOrNull(16) ?: return@mapNotNull null
            provider to argb
        }.toMap()
}
