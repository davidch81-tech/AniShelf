package dev.davidhua.anishelf.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.Prefs
import dev.davidhua.anishelf.data.confirmedAlarmPremiere
import dev.davidhua.anishelf.data.wantsAiringReminder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 每集一条精确闹钟：开播时间 - 提前分钟数。
 * TMDb 只有日期，具体时间来自 TVmaze 的 airstamp。
 * 另外保留每天 09:00 的兜底扫描，防止时区/网络问题漏掉。
 */
object ReminderScheduler {
    const val EXTRA_ENTRY_ID = "entryId"
    private const val DAILY_REQUEST = 1201

    fun scheduleDailyFallback(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextNineAmMillis(),
            AlarmManager.INTERVAL_DAY,
            dailyPendingIntent(context),
        )
    }

    /** 重新排程所有条目的开播前提醒。 */
    suspend fun reschedule(context: Context) {
        val app = context.applicationContext as? AniShelfApp ?: return
        val repository = app.container.repository
        val prefs = app.container.prefs

        // 清掉旧的（数据库里还留着的开播时间）
        runCatching {
            repository.entriesWithAirTimes().forEach { cancelEntry(context, it.id) }
        }

        if (!prefs.remindersEnabled) return
        ReminderNotifier.ensureChannel(context)

        val entries = runCatching { repository.ensureAirTimes() }.getOrDefault(emptyList())
        entries.forEach { scheduleEntry(context, prefs, it) }
        scheduleDailyFallback(context)
    }

    // Rebind only affected alarms after commit, without a network refresh or cancelling unrelated alarms.
    internal fun replaceEntries(context: Context, removed: List<Long>, retained: List<EntryEntity>) {
        val prefs = Prefs(context)
        removed.forEach { cancelEntry(context, it) }
        retained.forEach { entry ->
            cancelEntry(context, entry.id)
            if (prefs.remindersEnabled && entry.confirmedAlarmPremiere(LocalDate.now()) != null) {
                scheduleEntry(context, prefs, entry)
            }
        }
    }

    private fun scheduleEntry(context: Context, prefs: Prefs, entry: EntryEntity) {
        val at = entry.nextAirAtMillis ?: return
        if (!entry.wantsAiringReminder()) return
        val lead = entry.airReminderLeadMinutes ?: prefs.reminderLeadMinutes
        val trigger = at - lead * 60_000L
        if (trigger > System.currentTimeMillis()) setAlarm(context, entry.id, trigger)
    }

    private fun setAlarm(context: Context, entryId: Long, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = entryPendingIntent(context, entryId)
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (exactAllowed) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    internal fun cancelEntry(context: Context, entryId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(entryPendingIntent(context, entryId))
    }

    private fun entryPendingIntent(context: Context, entryId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (entryId and 0x7FFFFFFF).toInt(),
            Intent(context, ReminderReceiver::class.java).apply {
                // Preserve existing alarm identities except where request codes can collide.
                if (entryId == DAILY_REQUEST.toLong() || entryId > Int.MAX_VALUE) {
                    action = "dev.davidhua.anishelf.reminder.ENTRY.$entryId"
                }
                putExtra(EXTRA_ENTRY_ID, entryId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun dailyPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            DAILY_REQUEST,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun nextNineAmMillis(): Long {
        val zone = ZoneId.systemDefault()
        val now = java.time.ZonedDateTime.now(zone)
        var target = now.toLocalDate().atTime(LocalTime.of(9, 0)).atZone(zone)
        if (!target.isAfter(now)) {
            target = LocalDate.now().plusDays(1).atTime(9, 0).atZone(zone)
        }
        return target.toInstant().toEpochMilli()
    }
}
