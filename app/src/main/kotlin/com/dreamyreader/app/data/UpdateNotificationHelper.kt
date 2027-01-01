package com.dreamyreader.app.data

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
import com.dreamyreader.app.MainActivity
import com.dreamyreader.app.R

object UpdateNotificationHelper {
    const val CHANNEL_ID = "story_updates"
    const val EXTRA_NOVEL_SLUG = "extra_novel_slug"
    const val EXTRA_SOURCE_ID = "extra_source_id"
    const val EXTRA_OPEN_UPDATES = "extra_open_updates"
    private const val GROUP_KEY = "com.dreamyreader.STORY_UPDATES"
    private const val SUMMARY_ID = 9000

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Story Updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifications when novels in your library release new chapters."
        }
        manager.createNotificationChannel(channel)
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showUpdateNotifications(context: Context, updates: List<UpdateRecord>) {
        if (updates.isEmpty()) return
        ensureChannel(context)
        if (!canPostNotifications(context)) return

        val manager = NotificationManagerCompat.from(context)

        updates.take(6).forEachIndexed { idx, record ->
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_NOVEL_SLUG, record.slug)
                putExtra(EXTRA_SOURCE_ID, record.sourceId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                "${record.sourceId}::${record.slug}".hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val label = if (record.newFreeChaptersCount == 1 || record.newChaptersCount == 1) {
                "1 new free chapter"
            } else {
                "${maxOf(record.newFreeChaptersCount, record.newChaptersCount)} new free chapters"
            }
            val suffix = if (record.isSimulated) " (Test)" else ""
            val contentText = buildString {
                append(label)
                append(" available · ")
                append("Ch. ${if (record.newFreeChapters > 0) record.newFreeChapters else record.newTotalChapters} free")
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("${record.novelTitle}$suffix")
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setGroup(GROUP_KEY)
                .setContentIntent(pendingIntent)
                .build()

            try {
                manager.notify(9100 + idx, notification)
            } catch (_: SecurityException) {
                return
            }
        }

        if (updates.size > 1) {
            val summaryIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_UPDATES, true)
            }
            val summaryPending = PendingIntent.getActivity(
                context,
                SUMMARY_ID,
                summaryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val totalNew = updates.sumOf { maxOf(it.newFreeChaptersCount, it.newChaptersCount) }
            val summary = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("$totalNew new free chapters across ${updates.size} stories")
                .setContentText("Tap to view free updates in your Dreamy library.")
                .setGroup(GROUP_KEY)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(summaryPending)
                .build()

            try {
                manager.notify(SUMMARY_ID, summary)
            } catch (_: SecurityException) {
                // Ignore if permission revoked mid-run
            }
        }
    }
}
