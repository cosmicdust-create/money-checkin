package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppPreferences
import com.example.model.EntryMethod
import com.example.model.ReminderConfig
import com.example.model.ReminderFrequency
import com.example.model.SwipeGestureMode
import com.example.model.UiThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Calendar

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "money_checkin_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ENTRY_METHOD = stringPreferencesKey("entry_method")
        val SWIPE_GESTURE = stringPreferencesKey("swipe_gesture")
        val LAST_CAT_ID = stringPreferencesKey("last_cat_id")
        val LAST_SUB_ID = stringPreferencesKey("last_sub_id")
        val LAST_LOGGED_DATE = stringPreferencesKey("last_logged_date")

        // Reminder preferences
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_FREQUENCY = stringPreferencesKey("reminder_frequency")
        val REMINDER_INTERVAL_DAYS = intPreferencesKey("reminder_interval_days")
        val REMINDER_DAYS_OF_WEEK = stringSetPreferencesKey("reminder_days_of_week")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val REMINDER_SECOND_ENABLED = booleanPreferencesKey("reminder_second_enabled")
        val REMINDER_SECOND_HOUR = intPreferencesKey("reminder_second_hour")
        val REMINDER_SECOND_MINUTE = intPreferencesKey("reminder_second_minute")
        val REMINDER_SKIP_IF_LOGGED = booleanPreferencesKey("reminder_skip_if_logged")
        val REMINDER_CUSTOM_MESSAGE = stringPreferencesKey("reminder_custom_message")

        // App update check preferences
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val UPDATE_FEED_URL = stringPreferencesKey("update_feed_url")
        val LAST_UPDATE_CHECKED_MS = longPreferencesKey("last_update_checked_ms")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val defaultDays = setOf(
            Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
            Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY
        )
        val parsedDays = prefs[Keys.REMINDER_DAYS_OF_WEEK]
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: defaultDays

        val themeRaw = prefs[Keys.THEME_MODE]
        val themeMode = UiThemeMode.entries.firstOrNull { it.key == themeRaw } ?: UiThemeMode.LIGHT
        val entryRaw = prefs[Keys.ENTRY_METHOD]
        val entryMethod = EntryMethod.entries.firstOrNull { it.key == entryRaw } ?: EntryMethod.FLOATING
        val swipeRaw = prefs[Keys.SWIPE_GESTURE]
        val swipeMode = SwipeGestureMode.entries.firstOrNull { it.key == swipeRaw } ?: SwipeGestureMode.PAGE

        AppPreferences(
            language = prefs[Keys.LANGUAGE] ?: "vi",
            themeMode = themeMode,
            entryMethod = entryMethod,
            swipeGesture = swipeMode,
            lastCategoryId = prefs[Keys.LAST_CAT_ID] ?: "",
            lastSubcategoryId = prefs[Keys.LAST_SUB_ID] ?: "",
            lastLoggedDate = prefs[Keys.LAST_LOGGED_DATE] ?: "",
            reminder = ReminderConfig(
                enabled = prefs[Keys.REMINDER_ENABLED] ?: false,
                frequency = ReminderFrequency.fromKey(prefs[Keys.REMINDER_FREQUENCY]),
                intervalDays = (prefs[Keys.REMINDER_INTERVAL_DAYS] ?: 2).coerceIn(2, 30),
                daysOfWeek = parsedDays,
                hour = (prefs[Keys.REMINDER_HOUR] ?: 20).coerceIn(0, 23),
                minute = (prefs[Keys.REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
                secondTimeEnabled = prefs[Keys.REMINDER_SECOND_ENABLED] ?: false,
                secondHour = (prefs[Keys.REMINDER_SECOND_HOUR] ?: 12).coerceIn(0, 23),
                secondMinute = (prefs[Keys.REMINDER_SECOND_MINUTE] ?: 30).coerceIn(0, 59),
                skipIfLoggedToday = prefs[Keys.REMINDER_SKIP_IF_LOGGED] ?: false,
                customMessage = prefs[Keys.REMINDER_CUSTOM_MESSAGE] ?: ""
            ),
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            updateFeedUrl = prefs[Keys.UPDATE_FEED_URL]?.takeIf { it.isNotBlank() }
                ?: AppPreferences.DEFAULT_UPDATE_FEED,
            lastUpdateCheckedMs = prefs[Keys.LAST_UPDATE_CHECKED_MS] ?: 0L
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun setLanguage(lang: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = lang }
    }

    suspend fun setThemeMode(mode: UiThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setEntryMethod(method: EntryMethod) {
        context.dataStore.edit { it[Keys.ENTRY_METHOD] = method.key }
    }

    suspend fun setSwipeGesture(mode: SwipeGestureMode) {
        context.dataStore.edit { it[Keys.SWIPE_GESTURE] = mode.key }
    }

    suspend fun setLastUsedCategory(catId: String, subId: String, loggedDate: String) {
        context.dataStore.edit {
            it[Keys.LAST_CAT_ID] = catId
            it[Keys.LAST_SUB_ID] = subId
            it[Keys.LAST_LOGGED_DATE] = loggedDate
        }
    }

    suspend fun setLastLoggedDate(loggedDate: String) {
        context.dataStore.edit { it[Keys.LAST_LOGGED_DATE] = loggedDate }
    }

    suspend fun saveReminderConfig(config: ReminderConfig) {
        context.dataStore.edit {
            it[Keys.REMINDER_ENABLED] = config.enabled
            it[Keys.REMINDER_FREQUENCY] = config.frequency.key
            it[Keys.REMINDER_INTERVAL_DAYS] = config.intervalDays.coerceIn(2, 30)
            it[Keys.REMINDER_DAYS_OF_WEEK] = config.daysOfWeek.map { d -> d.toString() }.toSet()
            it[Keys.REMINDER_HOUR] = config.hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = config.minute.coerceIn(0, 59)
            it[Keys.REMINDER_SECOND_ENABLED] = config.secondTimeEnabled
            it[Keys.REMINDER_SECOND_HOUR] = config.secondHour.coerceIn(0, 23)
            it[Keys.REMINDER_SECOND_MINUTE] = config.secondMinute.coerceIn(0, 59)
            it[Keys.REMINDER_SKIP_IF_LOGGED] = config.skipIfLoggedToday
            it[Keys.REMINDER_CUSTOM_MESSAGE] = config.customMessage.take(160)
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setUpdateFeedUrl(url: String) {
        context.dataStore.edit { it[Keys.UPDATE_FEED_URL] = url.trim().take(300) }
    }

    suspend fun setLastUpdateCheckedMs(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_UPDATE_CHECKED_MS] = timestampMs }
    }
}
