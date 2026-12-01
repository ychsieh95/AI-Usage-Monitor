package cc.holey.aiusagemonitor.data

import android.content.Context
import cc.holey.aiusagemonitor.model.UsageSnapshot

class PrefsSnapshotPersistence(context: Context) : SnapshotPersistence {
    private val prefs = context.getSharedPreferences("usage_cache", Context.MODE_PRIVATE)

    override fun loadSnapshot(): UsageSnapshot =
        prefs.getString("snapshot", null)?.let(SnapshotCodec::decode) ?: UsageSnapshot.EMPTY

    override fun saveSnapshot(snapshot: UsageSnapshot) {
        prefs.edit().putString("snapshot", SnapshotCodec.encode(snapshot)).apply()
    }

    override fun loadFiredAlerts(): Set<String> = prefs.getStringSet("fired_alerts", emptySet()).orEmpty().toSet()

    override fun saveFiredAlerts(keys: Set<String>) {
        prefs.edit().putStringSet("fired_alerts", keys).apply()
    }
}
