package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.PreferencesRepository
import com.example.model.ReminderFrequency
import com.example.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class SpendingReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val slot = intent.getIntExtra(SpendingReminderScheduler.EXTRA_SLOT, 1)
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefsRepo = PreferencesRepository(appContext)
                val prefs = prefsRepo.getSnapshot()
                val config = prefs.reminder

                if (config.enabled) {
                    val todayCal = Calendar.getInstance()
                    val todayDate = FormatUtils.getLocalDateString(todayCal)
                    val todayDayOfWeek = todayCal.get(Calendar.DAY_OF_WEEK)

                    val dayMatches = when (config.frequency) {
                        ReminderFrequency.DAILY, ReminderFrequency.EVERY_N_DAYS -> true
                        ReminderFrequency.SPECIFIC_DAYS -> todayDayOfWeek in config.daysOfWeek
                    }

                    val skippedBecauseLogged = config.skipIfLoggedToday && prefs.lastLoggedDate == todayDate

                    if (dayMatches && !skippedBecauseLogged) {
                        ReminderNotificationHelper.showReminderNotification(
                            context = appContext,
                            lang = prefs.language,
                            customMessage = config.customMessage
                        )
                    }

                    SpendingReminderScheduler.rescheduleSlotAfterFire(appContext, config, slot)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
