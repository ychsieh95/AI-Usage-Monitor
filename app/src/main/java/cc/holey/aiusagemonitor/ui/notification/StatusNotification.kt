package cc.holey.aiusagemonitor.ui.notification

import cc.holey.aiusagemonitor.ui.ResourceUsageText
import cc.holey.aiusagemonitor.ui.localizedContext

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import cc.holey.aiusagemonitor.AppGraph
import cc.holey.aiusagemonitor.MainActivity
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.ui.CardStatus
import cc.holey.aiusagemonitor.ui.UsageFormat
import kotlinx.coroutines.launch

/**
 * The always-on usage notification: an ongoing, silent notification that lists each signed-in provider's primary
 * limits. It is re-rendered whenever the snapshot changes (foreground polling and WorkManager background refresh)
 * and re-posted if the user swipes it away, which Android 14+ allows even for ongoing notifications.
 */
object StatusNotification {
    const val CHANNEL_ID = "usage_status"
    private const val NOTIFICATION_ID = 0x5747 // Distinct from the alert slots, which are hash codes of "PROVIDER:window".
    /** Between providers on the collapsed, scrolling line. */
    private const val COLLAPSED_SEPARATOR = "   •   "

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.status_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.status_notification_channel_description)
                setShowBadge(false)
            },
        )
    }

    /** Posts, refreshes, or removes the notification to match the current setting and snapshot. */
    fun update(context: Context) {
        val graph = AppGraph.get(context)
        val settings = graph.settingsStore.settings.value
        val nm = NotificationManagerCompat.from(context)
        if (!settings.statusNotificationEnabled) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        if (!graph.notifier.canPost()) return
        try {
            nm.notify(NOTIFICATION_ID, build(context))
        } catch (_: SecurityException) {
        }
    }

    private fun build(context: Context): Notification {
        val graph = AppGraph.get(context)
        val settings = graph.settingsStore.settings.value
        val snapshot = graph.repository.snapshot.value
        val now = System.currentTimeMillis() / 1000
        val localized = localizedContext(context, settings.language)
        val title = localized.getString(
            if (settings.displayMode == DisplayMode.REMAINING) {
                R.string.status_notification_title_remaining
            } else {
                R.string.status_notification_title_used
            },
        )
        val staleMark = localized.getString(R.string.status_notification_stale)
        val text = ResourceUsageText(context, settings.language)
        val cards = settings.providerOrder.map { provider ->
            UsageFormat.card(snapshot[provider], graph.repository.tokenOrigin(provider), settings, now, text = text)
        }
        val lines = cards.mapNotNull { UsageFormat.statusNotificationLine(it, staleMark) }
        val updatedAt = cards.mapNotNull { it.fetchedAtEpochSec }.maxOrNull()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentIntent(openAppIntent(context))
            .setDeleteIntent(receiverIntent(context, StatusNotificationActionReceiver.ACTION_REPOST, 1))
            .addAction(0, localized.getString(R.string.refresh), receiverIntent(context, StatusNotificationActionReceiver.ACTION_REFRESH, 2))
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setLocalOnly(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (updatedAt != null) {
            builder.setWhen(updatedAt * 1000).setShowWhen(true)
        } else {
            builder.setShowWhen(false)
        }
        val (collapsedText, expandedText) = if (lines.isEmpty()) {
            val signedIn = cards.any { it.status != CardStatus.SIGNED_OUT }
            val message = localized.getString(if (signedIn) R.string.widget_loading else R.string.status_notification_signed_out)
            message to message
        } else {
            lines.joinToString(COLLAPSED_SEPARATOR) to lines.joinToString("\n")
        }
        // Plain title/text stay set for accessibility and for surfaces that ignore custom views.
        builder.setContentText(collapsedText)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(statusViews(context, R.layout.notification_status_collapsed, title, collapsedText))
            .setCustomBigContentView(statusViews(context, R.layout.notification_status_expanded, title, expandedText))
        return builder.build().apply { flags = flags or Notification.FLAG_NO_CLEAR or Notification.FLAG_ONGOING_EVENT }
    }

    private fun statusViews(context: Context, layout: Int, title: String, text: String): RemoteViews =
        RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.status_title, title)
            setTextViewText(R.id.status_text, text)
        }

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        NOTIFICATION_ID,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun receiverIntent(context: Context, action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, StatusNotificationActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

}

/**
 * Restores the notification after a reboot or app update. Exported only so the system can deliver these protected
 * broadcasts, which other apps cannot send; any other action is ignored.
 */
class StatusNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                StatusNotification.update(context.applicationContext)
        }
    }
}

/**
 * Re-posts the notification after a swipe and runs its Refresh action. Not exported: only the notification's own
 * PendingIntents, which run as this app, can reach it.
 */
class StatusNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> {
                val pending = goAsync()
                val graph = AppGraph.get(context)
                graph.scope.launch {
                    try {
                        // The repository's snapshot callback re-renders the notification; backoff is still respected.
                        graph.repository.refresh(force = true)
                    } finally {
                        StatusNotification.update(context.applicationContext)
                        pending.finish()
                    }
                }
            }
            // Swipe-away just restores the notification if it is still enabled.
            ACTION_REPOST -> StatusNotification.update(context.applicationContext)
        }
    }

    companion object {
        const val ACTION_REPOST = "cc.holey.aiusagemonitor.action.REPOST_STATUS_NOTIFICATION"
        const val ACTION_REFRESH = "cc.holey.aiusagemonitor.action.REFRESH_STATUS_NOTIFICATION"
    }
}
