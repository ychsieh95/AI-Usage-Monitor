package cc.holey.aiusagemonitor.parse

import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageWindow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Parses `GET https://chatgpt.com/backend-api/wham/usage` (snake_case, what Codex CLI calls).
 * Also accepts the camelCase shape of the Codex app-server `account/rateLimits/read` result.
 *
 * ```json
 * { "plan_type": "pro",
 *   "rate_limit": { "allowed": true, "limit_reached": false,
 *     "primary_window":   {"used_percent": 7,  "limit_window_seconds": 18000,  "reset_after_seconds": 9000, "reset_at": 1764000000},
 *     "secondary_window": {"used_percent": 31, "limit_window_seconds": 604800, "reset_after_seconds": …,   "reset_at": …} },
 *   "credits": {"has_credits": true, "unlimited": false, "balance": "715"},
 *   "additional_rate_limits": [ {"limit_name": "…", "rate_limit": {…}} ] }
 * ```
 */
object CodexUsageParser {
    private const val FIVE_HOUR_MIN = 300
    private const val WEEK_MIN = 10080

    fun parse(body: String, nowEpochSec: Long): ProviderUsage {
        var root = Json.parseToJsonElement(body) as? JsonObject
            ?: throw UsageParseException("Codex usage response is not a JSON object")
        root.obj("result")?.let { root = it } // JSON-RPC envelope from app-server

        val limits = root.obj("rate_limit", "rateLimit")
            ?: root.obj("rateLimitsByLimitId")?.obj("codex")
            ?: root.obj("rateLimits")
            ?: root
        val primary = limits.obj("primary_window", "primary")?.let { window("primary", it, nowEpochSec) }
        val secondary = limits.obj("secondary_window", "secondary")?.let { window("secondary", it, nowEpochSec) }
        if (primary == null && secondary == null && root.obj("credits") == null && limits.obj("credits") == null) {
            throw UsageParseException("Codex usage response has no known fields")
        }

        val slotted = slot(primary, secondary)

        val additional = root.arr("additional_rate_limits", "additionalRateLimits").orEmpty().flatMap { el ->
            val o = el as? JsonObject ?: return@flatMap emptyList()
            val name = o.str("limit_name", "limitName", "metered_feature", "meteredFeature") ?: "Additional"
            val rl = o.obj("rate_limit", "rateLimit") ?: o
            listOfNotNull(
                rl.obj("primary_window", "primary")?.let { window("$name:primary", it, nowEpochSec) },
                rl.obj("secondary_window", "secondary")?.let { window("$name:secondary", it, nowEpochSec) },
            ).map { it.copy(label = "$name · ${it.label}") }
        }

        val creditsObj = root.obj("credits") ?: limits.obj("credits")
        val credits = creditsObj?.let {
            CreditInfo(
                balance = it.num("balance"),
                unlimited = it.bool("unlimited") ?: false,
                enabled = it.bool("has_credits", "hasCredits"),
            )
        }
        val autoReload = creditsObj?.autoReloadFlag() ?: root.autoReloadFlag()

        return ProviderUsage(
            provider = Provider.CODEX,
            fiveHour = slotted.fiveHour,
            weekly = slotted.weekly,
            otherWindows = slotted.others + additional,
            credits = credits,
            autoReload = autoReload.toStatus(),
            planType = root.str("plan_type", "planType"),
            limitReached = limits.bool("limit_reached", "limitReached")
                ?: limits.bool("allowed")?.not(),
            fetchedAtEpochSec = nowEpochSec,
        )
    }

    private data class Slots(val fiveHour: UsageWindow?, val weekly: UsageWindow?, val others: List<UsageWindow>)

    /** Place windows by duration; fall back to position (primary = short, secondary = long) when unknown. */
    private fun slot(primary: UsageWindow?, secondary: UsageWindow?): Slots {
        val all = listOfNotNull(primary, secondary)
        var five = all.firstOrNull { it.windowMinutes == FIVE_HOUR_MIN }
        var week = all.firstOrNull { it.windowMinutes == WEEK_MIN }
        if (five == null && primary?.windowMinutes == null) five = primary
        if (week == null && secondary?.windowMinutes == null) week = secondary
        val others = all.filter { it !== five && it !== week }
        return Slots(five?.copy(id = "five_hour", label = "5-hour"), week?.copy(id = "weekly", label = "Weekly"), others)
    }

    private fun window(id: String, o: JsonObject, now: Long): UsageWindow {
        val minutes = o.long("limit_window_seconds", "limitWindowSeconds")?.let { (it / 60).toInt() }
            ?: o.long("window_minutes", "windowDurationMins", "windowMinutes")?.toInt()
        val resetsAt = o.epochSec("reset_at", "resetsAt", "resets_at")
            ?: o.long("reset_after_seconds", "resetAfterSeconds")?.let { now + it }
        return UsageWindow(
            id = id,
            label = minutes?.let(::durationLabel) ?: id.replaceFirstChar { it.uppercase() },
            usedPercent = (o.num("used_percent", "usedPercent") ?: 0.0).coerceIn(0.0, 100.0),
            windowMinutes = minutes,
            resetsAtEpochSec = resetsAt,
        )
    }

    internal fun durationLabel(minutes: Int): String = when {
        minutes == WEEK_MIN -> "Weekly"
        minutes % 1440 == 0 -> "${minutes / 1440}-day"
        minutes % 60 == 0 -> "${minutes / 60}-hour"
        else -> "$minutes-min"
    }
}
