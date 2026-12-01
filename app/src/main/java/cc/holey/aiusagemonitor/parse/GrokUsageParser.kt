package cc.holey.aiusagemonitor.parse

import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageWindow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Parses Grok Build billing via `https://cli-chat-proxy.grok.com/v1` (shapes from xai-org/grok-build
 * `crates/codegen/xai-grok-shell/src/extensions/billing.rs`).
 *
 * - `GET /billing?format=credits` → `{"config":{"creditUsagePercent":43.0,"currentPeriod":{"type":"USAGE_PERIOD_TYPE_WEEKLY","start":"…","end":"…"},
 *   "prepaidBalance":{"val":1446},"onDemandCap":{"val":5000},"onDemandUsed":{"val":0}},"onDemandEnabled":true,"subscriptionTier":"SuperGrok"}`
 *   (money is USD cents in `{val}`; proto3 JSON omits zeros, so `{}` = 0 and a missing percent in an active period = 0%).
 * - `GET /auto-topup-rule` → `{"rule":{"enabled":true,"minBeforeHittingSl":{"val":500},"topupAmount":{"val":1000}}}`
 * - `GET /settings` → `{"subscription_tier_display":"SuperGrok Heavy", …}`
 */
object GrokUsageParser {
    private const val WEEK_MIN = 10080

    fun parse(billingBody: String, autoTopupBody: String?, settingsBody: String?, nowEpochSec: Long): ProviderUsage {
        val root = Json.parseToJsonElement(billingBody) as? JsonObject
            ?: throw UsageParseException("Grok billing response is not a JSON object")
        val config = root.obj("config") ?: throw UsageParseException("Grok billing response has no config")

        val period = config.obj("currentPeriod", "current_period")
        val start = period?.epochSec("start") ?: config.epochSec("billingPeriodStart", "billing_period_start")
        val end = period?.epochSec("end") ?: config.epochSec("billingPeriodEnd", "billing_period_end")
        val type = period?.str("type").orEmpty()
        val minutes = if (start != null && end != null && end > start) ((end - start) / 60).toInt() else null

        val legacyUsed = cents(config, "used")
        val legacyLimit = cents(config, "monthlyLimit", "monthly_limit")
        val percent = config.num("creditUsagePercent", "credit_usage_percent")
            ?: if (legacyUsed != null && legacyLimit != null && legacyLimit > 0) legacyUsed / legacyLimit * 100 else null
            ?: if (end != null && end > nowEpochSec) 0.0 else null // proto3 omits 0 in an active period

        val window = percent?.let {
            val weekly = "WEEKLY" in type || minutes == WEEK_MIN
            UsageWindow(
                id = if (weekly) "weekly" else "credits",
                label = when {
                    weekly -> "Weekly"
                    "MONTHLY" in type -> "Monthly"
                    minutes != null -> CodexUsageParser.durationLabel(minutes)
                    else -> "Credits"
                },
                usedPercent = it.coerceIn(0.0, 100.0),
                windowMinutes = minutes ?: if (weekly) WEEK_MIN else null,
                resetsAtEpochSec = end,
            )
        }

        val credits = CreditInfo(
            balance = cents(config, "prepaidBalance", "prepaid_balance"),
            used = cents(config, "onDemandUsed", "on_demand_used"),
            limit = cents(config, "onDemandCap", "on_demand_cap"),
            currency = "USD",
            enabled = root.bool("onDemandEnabled", "on_demand_enabled"),
        )

        val autoReload = autoTopupBody?.let { body ->
            runCatching {
                val o = Json.parseToJsonElement(body) as JsonObject
                val rule = o["rule"]
                // proto3 omits `enabled: false`; a missing/null rule means no auto top-up configured.
                if (rule == null || rule is JsonNull) false else (rule as? JsonObject)?.bool("enabled") ?: false
            }.getOrNull()
        }.toStatus()

        val settings = settingsBody?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() }
        val plan = root.str("subscriptionTier", "subscription_tier")
            ?: settings?.str("subscription_tier_display", "subscriptionTierDisplay", "subscription_tier", "subscriptionTier")

        val isWeekly = window?.id == "weekly"
        return ProviderUsage(
            provider = Provider.GROK,
            fiveHour = null,
            weekly = window?.takeIf { isWeekly },
            otherWindows = listOfNotNull(window?.takeIf { !isWeekly }),
            credits = credits,
            autoReload = autoReload,
            planType = plan,
            limitReached = window?.let { it.usedPercent >= 100.0 },
            fetchedAtEpochSec = nowEpochSec,
        )
    }

    /** `{"val": 1446}` cents → 14.46; `{}` → 0.0; absent → null. */
    private fun cents(o: JsonObject, vararg keys: String): Double? {
        val c = o.obj(*keys) ?: return null
        return (c.num("val") ?: 0.0) / 100.0
    }
}
