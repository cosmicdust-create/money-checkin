package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.UpdateChecker
import com.example.model.EntryMethod
import com.example.model.ReminderFrequency
import com.example.model.SwipeGestureMode
import com.example.model.UiThemeMode
import com.example.model.UpdateInfo
import com.example.notifications.SpendingReminderScheduler
import com.example.util.FormatUtils
import com.example.util.Strings
import com.example.viewmodel.BudgetSnapshot
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    snapshot: BudgetSnapshot,
    lang: String,
    onLanguageChange: (String) -> Unit,
    onThemeChange: (UiThemeMode) -> Unit,
    onEntryMethodChange: (EntryMethod) -> Unit,
    onSwipeGestureChange: (SwipeGestureMode) -> Unit,
    onToggleAutoBudget: (Boolean) -> Unit,
    onOpenAutoBudgetEditor: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    onOpenReminderSettings: () -> Unit,
    onExportJsonString: () -> String,
    onExportCsvString: () -> String,
    onImportJsonString: (String) -> Unit,
    onResetAllData: () -> Unit,
    onSimulateNewMonth: () -> Unit,
    availableUpdate: UpdateInfo?,
    isCheckingUpdates: Boolean,
    isDownloadingUpdate: Boolean,
    updateDownloadProgress: Float?,
    hasPendingApk: Boolean,
    updateCheckStatus: String?,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onSaveUpdateFeedUrl: (String) -> Unit,
    onDownloadAndInstallUpdate: (UpdateInfo) -> Unit,
    onInstallDownloadedApk: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showResetConfirm by remember { mutableStateOf(false) }
    var feedUrlInput by remember(snapshot.prefs.updateFeedUrl) {
        mutableStateOf(snapshot.prefs.updateFeedUrl)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(onExportJsonString().toByteArray(Charsets.UTF_8))
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(onExportCsvString().toByteArray(Charsets.UTF_8))
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (!content.isNullOrBlank()) {
                onImportJsonString(content)
            }
        }
    }

    val reminder = snapshot.prefs.reminder
    val reminderSummary = remember(reminder, lang) {
        if (!reminder.enabled) {
            Strings.get(lang, "reminder.descOff")
        } else {
            val time1 = FormatUtils.formatTimeDisplay(reminder.hour, reminder.minute)
            val times = if (reminder.secondTimeEnabled) {
                "$time1 & ${FormatUtils.formatTimeDisplay(reminder.secondHour, reminder.secondMinute)}"
            } else time1
            val freqText = when (reminder.frequency) {
                ReminderFrequency.DAILY -> Strings.get(lang, "reminder.freqDaily")
                ReminderFrequency.SPECIFIC_DAYS -> reminder.daysOfWeek
                    .sorted()
                    .joinToString(", ") { Strings.dayShortLabel(lang, it) }
                ReminderFrequency.EVERY_N_DAYS -> Strings.get(lang, "reminder.everyNDaysLabel")
                    .replace("{n}", reminder.intervalDays.toString())
            }
            val nextPreview = SpendingReminderScheduler.formatNextPingPreview(reminder, lang)
            if (nextPreview != null) "$freqText • $times\n${Strings.get(lang, "reminder.nextPing")}: $nextPreview"
            else "$freqText • $times"
        }
    }

    val currentUser = Firebase.auth.currentUser

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // NEW FEATURE: Spending Reminder Notifications Card
        item(key = "settings_reminders") {
            Surface(
                onClick = onOpenReminderSettings,
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_reminder_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = Strings.get(lang, "reminder.title"),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Strings.get(lang, "reminder.title"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = reminderSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenReminderSettings,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (lang == "vi") "Cấu hình" else "Configure")
                    }
                }
            }
        }

        // Entry Method
        item(key = "settings_entry") {
            SettingsCard(title = Strings.get(lang, "settings.entryMethod")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = snapshot.prefs.entryMethod == EntryMethod.FLOATING,
                        onClick = { onEntryMethodChange(EntryMethod.FLOATING) },
                        label = { Text(Strings.get(lang, "settings.entryFloating")) }
                    )
                    FilterChip(
                        selected = snapshot.prefs.entryMethod == EntryMethod.PLUS,
                        onClick = { onEntryMethodChange(EntryMethod.PLUS) },
                        label = { Text(Strings.get(lang, "settings.entryPlus")) }
                    )
                }
            }
        }

        // Language & Theme
        item(key = "settings_lang_theme") {
            SettingsCard(title = Strings.get(lang, "settings.language")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = lang == "vi",
                        onClick = { onLanguageChange("vi") },
                        label = { Text(Strings.get(lang, "settings.vietnamese")) },
                        modifier = Modifier.testTag("settings_lang_vi")
                    )
                    FilterChip(
                        selected = lang == "en",
                        onClick = { onLanguageChange("en") },
                        label = { Text(Strings.get(lang, "settings.english")) },
                        modifier = Modifier.testTag("settings_lang_en")
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = Strings.get(lang, "settings.appearance"),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = snapshot.prefs.themeMode == UiThemeMode.LIGHT,
                        onClick = { onThemeChange(UiThemeMode.LIGHT) },
                        label = { Text(Strings.get(lang, "settings.lightMode")) }
                    )
                    FilterChip(
                        selected = snapshot.prefs.themeMode == UiThemeMode.DARK,
                        onClick = { onThemeChange(UiThemeMode.DARK) },
                        label = { Text(Strings.get(lang, "settings.darkMode")) }
                    )
                    FilterChip(
                        selected = snapshot.prefs.themeMode == UiThemeMode.SYSTEM,
                        onClick = { onThemeChange(UiThemeMode.SYSTEM) },
                        label = { Text(Strings.get(lang, "settings.systemMode")) }
                    )
                }
            }
        }

        // Gestures
        item(key = "settings_gestures") {
            SettingsCard(title = Strings.get(lang, "settings.gestures")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = snapshot.prefs.swipeGesture == SwipeGestureMode.PAGE,
                        onClick = { onSwipeGestureChange(SwipeGestureMode.PAGE) },
                        label = { Text(Strings.get(lang, "settings.gesturePage")) }
                    )
                    FilterChip(
                        selected = snapshot.prefs.swipeGesture == SwipeGestureMode.MONTH,
                        onClick = { onSwipeGestureChange(SwipeGestureMode.MONTH) },
                        label = { Text(Strings.get(lang, "settings.gestureMonth")) }
                    )
                }
            }
        }

        // Categories & Auto-Budgeting
        item(key = "settings_categories") {
            SettingsCard(title = Strings.get(lang, "settings.categories")) {
                OutlinedButton(
                    onClick = onOpenCategoryManager,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.get(lang, "settings.manageCategories"))
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(Strings.get(lang, "settings.automaticBudgeting"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            Strings.get(lang, "settings.autoBudgetingDesc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = snapshot.userSettings?.autoBudgeting == true,
                        onCheckedChange = { enabled ->
                            if (enabled) onOpenAutoBudgetEditor() else onToggleAutoBudget(false)
                        }
                    )
                }
                if (snapshot.userSettings?.autoBudgeting == true) {
                    OutlinedButton(
                        onClick = onOpenAutoBudgetEditor,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PieChart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(Strings.get(lang, "main.percentWarnBtn"))
                    }
                }
            }
        }

        // Data Export / Import / Reset
        item(key = "settings_data") {
            SettingsCard(title = Strings.get(lang, "settings.data")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("money_checkin_backup.json") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(Strings.get(lang, "settings.exportJSON"))
                    }
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("money_checkin_transactions.csv") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(Strings.get(lang, "settings.exportCSV"))
                    }
                }
                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Upload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.get(lang, "settings.importJSON"))
                }
                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.get(lang, "settings.resetData"))
                }
            }
        }

        // Currency & Developer
        item(key = "settings_currency_dev") {
            SettingsCard(title = Strings.get(lang, "settings.currency")) {
                Text(Strings.get(lang, "settings.currencyVND"), style = MaterialTheme.typography.titleSmall)
                Text(
                    Strings.get(lang, "settings.formatDesc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(Strings.get(lang, "settings.developer"), style = MaterialTheme.typography.titleSmall)
                Text(
                    Strings.get(lang, "settings.simulateDesc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onSimulateNewMonth,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.get(lang, "simulate.newMonth"))
                }
            }
        }

        // App Updates (auto-fetch + in-app APK download & install)
        item(key = "settings_updates") {
            SettingsCard(title = Strings.get(lang, "updates.title")) {
                Text(
                    text = "${Strings.get(lang, "updates.currentVersion")}: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(Strings.get(lang, "updates.autoCheck"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            Strings.get(lang, "updates.autoCheckDesc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = snapshot.prefs.autoCheckUpdates,
                        onCheckedChange = onToggleAutoCheckUpdates
                    )
                }
                OutlinedTextField(
                    value = feedUrlInput,
                    onValueChange = { feedUrlInput = it },
                    label = { Text(Strings.get(lang, "updates.feedUrlLabel")) },
                    placeholder = { Text(Strings.get(lang, "updates.feedUrlHint")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_update_feed_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_updates_card"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSaveUpdateFeedUrl(feedUrlInput.trim()) },
                        enabled = !isCheckingUpdates && !isDownloadingUpdate,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_check_updates_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isCheckingUpdates) Strings.get(lang, "updates.checking")
                            else Strings.get(lang, "updates.checkNow")
                        )
                    }
                }
                if (isDownloadingUpdate) {
                    if (updateDownloadProgress != null) {
                        val pct = (updateDownloadProgress * 100).toInt().coerceIn(0, 100)
                        LinearProgressIndicator(
                            progress = { updateDownloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = Strings.get(lang, "updates.downloadingPct").replace("{pct}", pct.toString()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = Strings.get(lang, "updates.downloading"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else if (!updateCheckStatus.isNullOrBlank()) {
                    Text(
                        text = updateCheckStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (availableUpdate != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasPendingApk && !isDownloadingUpdate) {
                    Button(
                        onClick = onInstallDownloadedApk,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_install_apk_btn")
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(Strings.get(lang, "updates.installReadyBtn"))
                    }
                }
                if (availableUpdate != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onDownloadAndInstallUpdate(availableUpdate) },
                            enabled = !isDownloadingUpdate,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_update_btn")
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(lang, "updates.downloadBtn"))
                        }
                        OutlinedButton(
                            onClick = {
                                UpdateChecker.openUpdateInBrowser(context, availableUpdate.downloadUrl)
                            },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Rounded.OpenInBrowser,
                                contentDescription = Strings.get(lang, "updates.openInBrowserBtn")
                            )
                        }
                    }
                }
                Text(
                    text = Strings.get(lang, "updates.complianceNote"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Account & Sign Out
        item(key = "settings_account") {
            SettingsCard(title = Strings.get(lang, "settings.account")) {
                if (currentUser != null) {
                    Text(
                        text = currentUser.displayName?.takeIf { it.isNotBlank() } ?: (currentUser.email ?: currentUser.uid),
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (!currentUser.email.isNullOrBlank()) {
                        Text(
                            text = currentUser.email!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSignOut,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.get(lang, "settings.signOut"))
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(Strings.get(lang, "settings.resetData")) },
            text = { Text(Strings.get(lang, "settings.resetConfirm")) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(Strings.get(lang, "modal.confirm"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}
