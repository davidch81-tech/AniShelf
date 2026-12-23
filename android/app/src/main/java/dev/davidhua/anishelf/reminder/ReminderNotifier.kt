package dev.davidhua.anishelf.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.data.Prefs
import dev.davidhua.anishelf.data.WatchStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReminderNotifier {
    private const val CHANNEL_ID = "airing"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "新集播出",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "在看动画有新一集播出时提醒" },
        )
    }

    /** 单条目的“即将播出”提醒（由精确闹钟触发）。 */
    suspend fun notifyAiringSoon(context: Context, entryId: Long) {
        val prefs = Prefs(context)
        if (!prefs.remindersEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val app = context.applicationContext as? AniShelfApp ?: return
        val entry = app.container.repository.entry(entryId) ?: return
        val minutes = prefs.reminderLeadMinutes
        val airAt = entry.nextAirAtMillis

        val body = buildString {
            append(entry.title)
            entry.nextAirSeason?.let { append(" · 第 ").append(it).append(" 季") }
            entry.nextAirEpisode?.let { append(" · 第 ").append(it).append(" 集") }
            airAt?.let {
                append(" · ")
                append(
                    Instant.ofEpochMilli(it)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("HH:mm")),
                )
                append(" 播出")
            } ?: run {
                append(if (minutes > 0) " · $minutes 分钟后播出" else " · 即将播出")
            }
            entry.nextAirTitle?.takeIf { it.isNotBlank() }?.let { append("\n").append(it) }
        }

        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_anishelf)
            .setContentTitle(if (minutes > 0) "还有 $minutes 分钟开播" else "即将开播")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(entry.id.toInt(), notification)
        }
        app.container.repository.markAiringNotified(entry.id, System.currentTimeMillis())
    }

    suspend fun checkAndNotify(context: Context) {
        if (!Prefs(context).remindersEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val app = context.applicationContext as? AniShelfApp ?: return
        val repository = app.container.repository
        val today = LocalDate.now().toString()
        val due = repository.entriesWithNextAir().filter { entry ->
            entry.nextAirDate == today &&
                (entry.airReminder || entry.watchStatus == WatchStatus.WATCHING.raw) &&
                entry.notifiedAirDate != today
        }
        if (due.isEmpty()) return

        ensureChannel(context)
        due.forEach { entry ->
            val text = buildString {
                append(entry.title)
                entry.nextAirSeason?.let { append(" 第 ").append(it).append(" 季") }
                entry.nextAirEpisode?.let { append(" 第 ").append(it).append(" 集") }
                append(" 今天播出")
                entry.nextAirTitle?.takeIf { it.isNotBlank() }?.let { append("：").append(it) }
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_anishelf)
                .setContentTitle("有新一集可以看了")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(entry.id.toInt(), notification)
            }
        }
        due.forEach { repository.markAirNotified(it.id, today) }
    }
}
