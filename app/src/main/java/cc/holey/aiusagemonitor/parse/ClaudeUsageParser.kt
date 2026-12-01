package cc.holey.aiusagemonitor.parse

import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageWindow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Parses `GET https://api.anthropic.com/api/oauth/usage`.
 *
 * ```json
 * { "five_hour": {"utilization": 12.0, "resets_at": "2026-07-31T17:50:00+00:00"},
 *   "seven_day": {"utilization": 2.0,  "resets_at": "..."},
 *   "seven_day_opus": null, "seven_day_sonnet": {...},
 *   "extra_usage": {"is_enabled": true, "monthly_limit": 100, "used_credits": 6.32, "currency": "USD"} }
 * ```
 */
object ClaudeUsageParser {
    private const val FIVE_HOUR = "five_hour"
    private const val SEVEN_DAY = "seven_day"

    fun parse(body: String, nowEpochSec: Long): ProviderUsage {
        val root = Json.parseToJsonElement(body) as? JsonObject
            ?: throw UsageParseException("Claude usage response is not a JSON object")

        val fiveHour = root.obj(FIVE_HOUR)?.let { window(FIVE_HOUR, "5-hour", 300, it) }
        val weekly = root.obj(SEVEN_DAY)?.let { window(SEVEN_DAY, "Weekly", 10080, it) }
        if (fiveHour == null && weekly == null && root.obj("extra_usage") == null) {
            throw UsageParseException("Claude usage response has no known fields")
        }

        // Any other `{utilization: …}` object is a model- or feature-scoped window (e.g. seven_day_opus).
        val others = root.entries
            .filter { (k, _) -> k != FIVE_HOUR && k != SEVEN_DAY }
            .mapNotNull { (k, v) ->
                val o = v as? JsonObject ?: return@mapNotNull null
                if (o.num("utilization") == null) return@mapNotNull null
                window(k, humanize(k), if (k.startsWith("seven_day")) 10080 else null, o)
            }
            .sortedBy { it.id }

        val extra = root.obj("extra_usage")
        val credits = extra?.let {
            CreditInfo(
                used = it.num("used_credits", "used"),
                limit = it.num("monthly_limit", "limit"),
                currency = it.str("currency"),
                enabled = it.bool("is_enabled", "enabled"),
            )
        }
        // Prefer an explicit auto-reload flag; otherwise follow the desktop companion's convention
        // that enabled extra usage == auto-reload on (spend is drawn automatically as needed).
        val autoReloadFlag = extra?.autoReloadFlag() ?: root.autoReloadFlag() ?: credits?.enabled
        return ProviderUsage(
            provider = Provider.CLAUDE,
            fiveHour = fiveHour,
            weekly = weekly,
            otherWindows = others,
            credits = credits,
            autoReload = autoReloadFlag.toStatus(),
            planType = root.str("plan", "plan_type", "subscription_type"),
            limitReached = listOfNotNull(fiveHour, weekly).takeIf { it.isNotEmpty() }?.any { it.usedPercent >= 100.0 },
            fetchedAtEpochSec = nowEpochSec,
        )
    }

    private fun window(id: String, label: String, minutes: Int?, o: JsonObject) = UsageWindow(
        id = id,
        label = label,
        usedPercent = (o.num("utilization") ?: 0.0).coerceIn(0.0, 100.0),
        windowMinutes = minutes,
        resetsAtEpochSec = o.epochSec("resets_at"),
    )

    /** `seven_day_opus` → `Weekly · Opus`. */
    internal fun humanize(key: String): String {
        val rest = key.removePrefix("seven_day").removePrefix("five_hour").trim('_')
        val prefix = when {
            key.startsWith("seven_day") -> "Weekly"
            key.startsWith("five_hour") -> "5-hour"
            else -> null
        }
        val tail = rest.split('_').filter { it.isNotEmpty() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            .replace("Oauth", "OAuth")
        return listOfNotNull(prefix, tail.ifEmpty { null }).joinToString(" · ").ifEmpty { key }
    }
}

internal fun Boolean?.toStatus() = when (this) {
    true -> AutoReloadStatus.ENABLED
    false -> AutoReloadStatus.DISABLED
    null -> AutoReloadStatus.UNKNOWN
}

class UsageParseException(message: String) : Exception(message)
