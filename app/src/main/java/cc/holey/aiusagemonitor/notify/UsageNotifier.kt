package cc.holey.aiusagemonitor.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cc.holey.aiusagemonitor.MainActivity
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.AlertSink
import kotlin.math.roundToInt

class UsageNotifier(private val context: Context) : AlertSink {
    companion object {
        const val CHANNEL_ID = "usage_alerts"
    }

    fun createChannel() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.notification_channel_description) }
        )
    }

    fun canPost(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    override fun post(alerts: List<UsageAlert>) {
        if (!canPost()) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val nm = NotificationManagerCompat.from(context)
        for (a in alerts) {
            val name = a.provider.displayName
            val (title, text) = when (a) {
                is UsageAlert.LowRemaining ->
                    "$name ${a.window.label.lowercase()} limit running low" to
                        "${a.window.remainingPercent.roundToInt()}% remaining."
                is UsageAlert.WindowReset ->
                    "$name ${a.window.label.lowercase()} limit reset" to
                        "${a.window.remainingPercent.roundToInt()}% available again."
            }
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                // One slot per provider+window so a newer alert replaces an older one.
                nm.notify("${a.provider}:${a.window.id}".hashCode(), n)
            } catch (_: SecurityException) { }
        }
    }
}
