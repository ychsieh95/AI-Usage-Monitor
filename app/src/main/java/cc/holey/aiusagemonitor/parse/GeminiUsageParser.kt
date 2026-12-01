package cc.holey.aiusagemonitor.parse

import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageWindow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.Locale

/**
 * Parses Gemini Code Assist quota.
 *
 * `POST cloudcode-pa.googleapis.com/v1internal:retrieveUserQuota` →
 * `{"buckets":[{"modelId":"gemini-2.5-pro","remainingFraction":0.8,"resetTime":"2026-11-20T00:00:00Z","tokenType":"REQUESTS"}]}`
 *
 * `loadCodeAssist` → `{"currentTier":{"id":"standard-tier","name":"…"},"paidTier":{"name":"…"},"cloudaicompanionProject":"…"}`
 *
 * Gemini has per-model (usually daily) request quotas instead of 5-hour/weekly windows, so every
 * model becomes an entry in [ProviderUsage.otherWindows], ordered Pro → Flash → Flash-Lite.
 * There is no credit/auto-reload concept for Gemini CLI.
 */
object GeminiUsageParser {
    data class Tier(val plan: String?, val projectId: String?)

    fun parseLoadCodeAssist(body: String): Tier {
        val o = Json.parseToJsonElement(body) as? JsonObject ?: throw UsageParseException("loadCodeAssist is not an object")
        val paid = o.obj("paidTier")?.str("name")
        val current = o.obj("currentTier")
        val plan = paid ?: when (current?.str("id")) {
            "standard-tier" -> "Standard"
            "free-tier" -> "Free"
            "legacy-tier" -> "Legacy"
            else -> current?.str("name")
        }
        val project = o.str("cloudaicompanionProject") ?: o.obj("cloudaicompanionProject")?.str("id")
        return Tier(plan, project)
    }

    fun parse(quotaBody: String, tier: Tier?, nowEpochSec: Long): ProviderUsage {
        val root = Json.parseToJsonElement(quotaBody) as? JsonObject
            ?: throw UsageParseException("Gemini quota response is not a JSON object")
        val buckets = root.arr("buckets") ?: throw UsageParseException("Gemini quota response has no buckets")

        // Several buckets can exist per model (e.g. by token type); the tightest one wins.
        val perModel = buckets.mapNotNull { it as? JsonObject }
            .mapNotNull { b ->
                val model = b.str("modelId") ?: return@mapNotNull null
                val frac = b.num("remainingFraction") ?: return@mapNotNull null
                Triple(model, frac.coerceIn(0.0, 1.0), b.epochSec("resetTime"))
            }
            .groupBy { it.first }
            .map { (_, list) -> list.minBy { it.second } }

        val windows = perModel
            .sortedWith(compareBy({ familyRank(it.first) }, { it.first.reversed() }))
            .map { (model, frac, reset) ->
                UsageWindow(
                    id = "gemini:$model",
                    label = prettyModel(model),
                    usedPercent = (1.0 - frac) * 100.0,
                    windowMinutes = null,
                    resetsAtEpochSec = reset,
                )
            }
        return ProviderUsage(
            provider = Provider.GEMINI,
            fiveHour = null,
            weekly = null,
            otherWindows = windows,
            credits = null,
            autoReload = AutoReloadStatus.UNKNOWN,
            planType = tier?.plan,
            limitReached = windows.takeIf { it.isNotEmpty() }?.any { it.remainingPercent <= 0.0 },
            fetchedAtEpochSec = nowEpochSec,
        )
    }

    private fun familyRank(model: String) = when {
        "flash-lite" in model -> 2
        "flash" in model -> 1
        "pro" in model -> 0
        else -> 3
    }

    /** `gemini-2.5-flash-lite` → `Gemini 2.5 Flash-Lite`. */
    internal fun prettyModel(id: String): String = id.split('-').joinToString(" ") { part ->
        part.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }.replace("Flash Lite", "Flash-Lite")
}
