package cc.holey.aiusagemonitor.parse

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** Lenient accessors: upstream APIs are undocumented, so every field is optional. */
internal fun JsonObject.obj(vararg keys: String): JsonObject? =
    keys.firstNotNullOfOrNull { this[it] as? JsonObject }

internal fun JsonObject.arr(vararg keys: String): JsonArray? =
    keys.firstNotNullOfOrNull { this[it] as? JsonArray }

internal fun JsonObject.prim(vararg keys: String): JsonPrimitive? =
    keys.firstNotNullOfOrNull { k -> (this[k] as? JsonPrimitive)?.takeUnless { it is JsonNull } }

internal fun JsonObject.str(vararg keys: String): String? =
    prim(*keys)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }

/** Numbers may arrive as JSON numbers or numeric strings (Codex sends balance as a string). */
internal fun JsonObject.num(vararg keys: String): Double? =
    keys.firstNotNullOfOrNull { k -> prim(k)?.let { it.doubleOrNull ?: it.contentOrNull?.trim()?.toDoubleOrNull() } }

internal fun JsonObject.long(vararg keys: String): Long? =
    keys.firstNotNullOfOrNull { k -> prim(k)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() } }

internal fun JsonObject.bool(vararg keys: String): Boolean? =
    keys.firstNotNullOfOrNull { k -> prim(k)?.booleanOrNull }

/** Accepts epoch seconds, epoch millis, or ISO-8601 strings. */
internal fun JsonObject.epochSec(vararg keys: String): Long? = keys.firstNotNullOfOrNull { k ->
    val p = prim(k) ?: return@firstNotNullOfOrNull null
    if (p.isString) parseIsoEpochSec(p.content)
    else p.longOrNull?.let { if (it > 100_000_000_000L) it / 1000 else it }
}

internal fun parseIsoEpochSec(text: String): Long? = try {
    OffsetDateTime.parse(text.trim().replace(" ", "T")).toEpochSecond()
} catch (_: DateTimeParseException) {
    text.trim().toLongOrNull()
}

internal fun JsonElement?.asObj(): JsonObject? = this as? JsonObject

/** Auto-reload has no documented field; these are the spellings seen across Codex/Claude clients. */
internal val AUTO_RELOAD_KEYS = arrayOf(
    "auto_reload_enabled", "autoReloadEnabled",
    "automatic_reload_enabled", "automaticReloadEnabled",
    "auto_reload", "autoReload",
    "auto_recharge_enabled", "autoRechargeEnabled",
    "auto_top_up_enabled", "autoTopUpEnabled",
)

/** Reads an auto-reload flag; also accepts a nested object like `"auto_reload": {"enabled": true}`. */
internal fun JsonObject.autoReloadFlag(): Boolean? {
    bool(*AUTO_RELOAD_KEYS)?.let { return it }
    for (k in AUTO_RELOAD_KEYS) {
        val nested = this[k] as? JsonObject ?: continue
        nested.bool("enabled", "is_enabled", "isEnabled")?.let { return it }
    }
    return null
}
