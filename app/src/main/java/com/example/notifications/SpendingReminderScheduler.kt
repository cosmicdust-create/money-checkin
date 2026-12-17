package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.model.ReminderConfig
import com.example.model.ReminderFrequency
import com.example.util.FormatUtils
import java.util.Calendar

object SpendingReminderScheduler {
    private const val REQUEST_CODE_PRIMARY = 1001
    private const val REQUEST_CODE_SECONDARY = 1002
    const val EXTRA_SLOT = "extra_slot"

    fun schedule(context: Context, config: ReminderConfig) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelSlot(context, alarmManager, REQUEST_CODE_PRIMARY)
        cancelSlot(context, alarmManager, REQUEST_CODE_SECONDARY)

        if (!config.enabled) return

        val now = System.currentTimeMillis()
        computeNextTriggerMillis(config, now, slot = 1, skipTodayIfElapsed = true)?.let { triggerMs ->
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMs,
                buildPendingIntent(context, REQUEST_CODE_PRIMARY, slot = 1)
            )
        }

        if (config.secondTimeEnabled) {
            computeNextTriggerMillis(config, now, slot = 2, skipTodayIfElapsed = true)?.let { triggerMs ->
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMs,
                    buildPendingIntent(context, REQUEST_CODE_SECONDARY, slot = 2)
                )
            }
        }
    }

    fun rescheduleSlotAfterFire(context: Context, config: ReminderConfig, slot: Int) {
        if (!config.enabled) return
        if (slot == 2 && !config.secondTimeEnabled) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val requestCode = if (slot == 2) REQUEST_CODE_SECONDARY else REQUEST_CODE_PRIMARY

        val baseTimeMs = System.currentTimeMillis() + 61_000L
        val nextTrigger = if (config.frequency == ReminderFrequency.EVERY_N_DAYS) {
            val h = if (slot == 2) config.secondHour else config.hour
            val m = if (slot == 2) config.secondMinute else config.minute
            Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                add(Calendar.DAY_OF_YEAR, config.intervalDays.coerceIn(2, 30))
                set(Calendar.HOUR_OF_DAY, h.coerceIn(0, 23))
                set(Calendar.MINUTE, m.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } else {
            computeNextTriggerMillis(config, baseTimeMs, slot = slot, skipTodayIfElapsed = true)
        }

        nextTrigger?.let { triggerMs ->
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMs,
                buildPendingIntent(context, requestCode, slot)
            )
        }
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelSlot(context, alarmManager, REQUEST_CODE_PRIMARY)
        cancelSlot(context, alarmManager, REQUEST_CODE_SECONDARY)
    }

    fun computeEarliestNextTriggerMillis(config: ReminderConfig, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (!config.enabled) return null
        val t1 = computeNextTriggerMillis(config, nowMillis, slot = 1, skipTodayIfElapsed = true)
        val t2 = if (config.secondTimeEnabled) {
            computeNextTriggerMillis(config, nowMillis, slot = 2, skipTodayIfElapsed = true)
        } else null
        return listOfNotNull(t1, t2).minOrNull()
    }

    fun formatNextPingPreview(config: ReminderConfig, lang: String, nowMillis: Long = System.currentTimeMillis()): String? {
        val nextMs = computeEarliestNextTriggerMillis(config, nowMillis) ?: return null
        val nextCal = Calendar.getInstance().apply { timeInMillis = nextMs }
        val todayCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val tomorrowCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }

        val timeStr = FormatUtils.formatTimeDisplay(
            nextCal.get(Calendar.HOUR_OF_DAY),
            nextCal.get(Calendar.MINUTE)
        )
        val sameDay = { a: Calendar, b: Calendar ->
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
                a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        }

        return when {
            sameDay(nextCal, todayCal) -> if (lang == "vi") "Hôm nay lúc $timeStr" else "Today at $timeStr"
            sameDay(nextCal, tomorrowCal) -> if (lang == "vi") "Ngày mai lúc $timeStr" else "Tomorrow at $timeStr"
            else -> {
                val dateStr = FormatUtils.getLocalDateString(nextCal)
                "$dateStr • $timeStr"
            }
        }
    }

    private fun computeNextTriggerMillis(
        config: ReminderConfig,
        nowMillis: Long,
        slot: Int,
        skipTodayIfElapsed: Boolean
    ): Long? {
        val targetHour = (if (slot == 2) config.secondHour else config.hour).coerceIn(0, 23)
        val targetMinute = (if (slot == 2) config.secondMinute else config.minute).coerceIn(0, 59)

        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (skipTodayIfElapsed && candidate.timeInMillis <= nowMillis + 5_000L) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        return when (config.frequency) {
            ReminderFrequency.DAILY -> candidate.timeInMillis
            ReminderFrequency.EVERY_N_DAYS -> candidate.timeInMillis
            ReminderFrequency.SPECIFIC_DAYS -> {
                val allowedDays = config.daysOfWeek
                if (allowedDays.isEmpty()) return null
                for (offset in 0..7) {
                    val dayOfWeek = candidate.get(Calendar.DAY_OF_WEEK)
                    if (dayOfWeek in allowedDays) {
                        return candidate.timeInMillis
                    }
                    candidate.add(Calendar.DAY_OF_YEAR, 1)
                }
                null
            }
        }
    }

    private fun buildPendingIntent(context: Context, requestCode: Int, slot: Int): PendingIntent {
        val intent = Intent(context, SpendingReminderReceiver::class.java).apply {
            putExtra(EXTRA_SLOT, slot)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelSlot(context: Context, alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, SpendingReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}
