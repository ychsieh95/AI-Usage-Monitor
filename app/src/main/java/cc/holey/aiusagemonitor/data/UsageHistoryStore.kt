package cc.holey.aiusagemonitor.data

import android.content.Context
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.RecordedWindow
import cc.holey.aiusagemonitor.model.UsageRecord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

/** Saved usage records, oldest first per provider. Holds percentages and times only, never tokens or accounts. */
interface HistoryPersistence {
    fun loadHistory(): Map<Provider, List<UsageRecord>>
    fun saveHistory(history: Map<Provider, List<UsageRecord>>)
}

object NoHistoryPersistence : HistoryPersistence {
    override fun loadHistory(): Map<Provider, List<UsageRecord>> = emptyMap()
    override fun saveHistory(history: Map<Provider, List<UsageRecord>>) = Unit
}

/** Stores history as JSON in app-private storage. The app disables backup, so it stays on the device. */
class FileHistoryPersistence(context: Context) : HistoryPersistence {
    private val file = File(context.filesDir, "usage_history.json")

    override fun loadHistory(): Map<Provider, List<UsageRecord>> =
        runCatching { if (file.isFile) HistoryCodec.decode(file.readText()) else emptyMap() }.getOrDefault(emptyMap())

    override fun saveHistory(history: Map<Provider, List<UsageRecord>>) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(HistoryCodec.encode(history))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }
}

/** Compact hand-written JSON: {"v":1,"providers":{"CLAUDE":[{"t":…,"w":[{"i","l","u","r"}]}]}}. */
object HistoryCodec {
    fun encode(history: Map<Provider, List<UsageRecord>>): String = buildJsonObject {
        put("v", 1)
        put("providers", buildJsonObject {
            history.forEach { (provider, records) ->
                put(provider.name, buildJsonArray {
                    records.forEach { record ->
                        add(buildJsonObject {
                            put("t", record.atEpochSec)
                            put("w", buildJsonArray {
                                record.windows.forEach { w ->
                                    add(buildJsonObject {
                                        put("i", w.id); put("l", w.label); put("u", w.usedPercent)
                                        w.resetsAtEpochSec?.let { put("r", it) }
                                    })
                                }
                            })
                        })
                    }
                })
            }
        })
    }.toString()

    fun decode(text: String): Map<Provider, List<UsageRecord>> = runCatching {
        val providers = (Json.parseToJsonElement(text) as JsonObject)["providers"] as JsonObject
        providers.mapNotNull { (name, value) ->
            val provider = Provider.entries.find { it.name == name } ?: return@mapNotNull null
            val records = (value as? JsonArray).orEmpty().mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                val at = (o["t"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
                val windows = (o["w"] as? JsonArray).orEmpty().mapNotNull { wItem ->
                    val w = wItem as? JsonObject ?: return@mapNotNull null
                    val id = (w["i"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                    val used = (w["u"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                    RecordedWindow(id, (w["l"] as? JsonPrimitive)?.contentOrNull ?: id, used, (w["r"] as? JsonPrimitive)?.longOrNull)
                }
                UsageRecord(at, windows)
            }.sortedBy { it.atEpochSec }
            provider to records
        }.toMap()
    }.getOrDefault(emptyMap())
}
