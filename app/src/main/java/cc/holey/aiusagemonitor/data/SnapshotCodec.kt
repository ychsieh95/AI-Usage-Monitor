package cc.holey.aiusagemonitor.data

import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderState
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageError
import cc.holey.aiusagemonitor.model.UsageErrorKind
import cc.holey.aiusagemonitor.model.UsageSnapshot
import cc.holey.aiusagemonitor.model.UsageWindow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Hand-written JSON codec for the cached snapshot (keeps us free of the serialization compiler plugin). */
object SnapshotCodec {
    fun encode(s: UsageSnapshot): String = buildJsonObject {
        put("v", 1)
        put("providers", buildJsonArray { s.providers.values.forEach { add(state(it)) } })
    }.toString()

    fun decode(text: String): UsageSnapshot = runCatching {
        val root = Json.parseToJsonElement(text) as JsonObject
        val states = (root["providers"] as JsonArray).mapNotNull { (it as? JsonObject)?.let(::state) }
        UsageSnapshot(UsageSnapshot.EMPTY.providers + states.associateBy { it.provider })
    }.getOrDefault(UsageSnapshot.EMPTY)

    private fun state(p: ProviderState) = buildJsonObject {
        put("provider", p.provider.name)
        put("signedIn", p.signedIn)
        putOpt("account", p.accountLabel)
        p.usage?.let { put("usage", usage(it)) }
        p.error?.let { e ->
            put("error", buildJsonObject {
                put("kind", e.kind.name); put("message", e.message); put("at", e.atEpochSec)
                e.retryAfterEpochSec?.let { put("retryAfter", it) }
            })
        }
        p.lastAttemptEpochSec?.let { put("lastAttempt", it) }
    }

    private fun usage(u: ProviderUsage) = buildJsonObject {
        put("provider", u.provider.name)
        u.fiveHour?.let { put("fiveHour", window(it)) }
        u.weekly?.let { put("weekly", window(it)) }
        put("others", JsonArray(u.otherWindows.map(::window)))
        u.credits?.let { c ->
            put("credits", buildJsonObject {
                c.balance?.let { put("balance", it) }; c.used?.let { put("used", it) }; c.limit?.let { put("limit", it) }
                putOpt("currency", c.currency); put("unlimited", c.unlimited); c.enabled?.let { put("enabled", it) }
            })
        }
        put("autoReload", u.autoReload.name)
        putOpt("plan", u.planType)
        u.limitReached?.let { put("limitReached", it) }
        put("fetchedAt", u.fetchedAtEpochSec)
    }

    private fun window(w: UsageWindow) = buildJsonObject {
        put("id", w.id); put("label", w.label); put("used", w.usedPercent)
        w.windowMinutes?.let { put("minutes", it) }; w.resetsAtEpochSec?.let { put("resetsAt", it) }
    }

    private fun JsonObjectBuilder.putOpt(k: String, v: String?) { if (v != null) put(k, v) }
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.o(k: String) = this[k] as? JsonObject

    private fun state(o: JsonObject) = ProviderState(
        provider = Provider.valueOf(o.s("provider")!!),
        signedIn = o.b("signedIn") ?: false,
        accountLabel = o.s("account"),
        usage = o.o("usage")?.let(::usage),
        error = o.o("error")?.let { e ->
            UsageError(
                kind = runCatching { UsageErrorKind.valueOf(e.s("kind")!!) }.getOrDefault(UsageErrorKind.UNKNOWN),
                message = e.s("message").orEmpty(), atEpochSec = e.l("at") ?: 0, retryAfterEpochSec = e.l("retryAfter"),
            )
        },
        lastAttemptEpochSec = o.l("lastAttempt"),
    )

    private fun usage(o: JsonObject) = ProviderUsage(
        provider = Provider.valueOf(o.s("provider")!!),
        fiveHour = o.o("fiveHour")?.let(::window),
        weekly = o.o("weekly")?.let(::window),
        otherWindows = (o["others"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::window) }.orEmpty(),
        credits = o.o("credits")?.let { c ->
            CreditInfo(c.d("balance"), c.d("used"), c.d("limit"), c.s("currency"), c.b("unlimited") ?: false, c.b("enabled"))
        },
        autoReload = runCatching { AutoReloadStatus.valueOf(o.s("autoReload")!!) }.getOrDefault(AutoReloadStatus.UNKNOWN),
        planType = o.s("plan"),
        limitReached = o.b("limitReached"),
        fetchedAtEpochSec = o.l("fetchedAt") ?: 0,
    )

    private fun window(o: JsonObject) = UsageWindow(
        id = o.s("id").orEmpty(), label = o.s("label").orEmpty(), usedPercent = o.d("used") ?: 0.0,
        windowMinutes = o.l("minutes")?.toInt(), resetsAtEpochSec = o.l("resetsAt"),
    )
}
