package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ReminderConfig
import com.example.model.ReminderFrequency
import com.example.notifications.ReminderNotificationHelper
import com.example.notifications.SpendingReminderScheduler
import com.example.util.FormatUtils
import com.example.util.Strings
import java.util.Calendar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderSettingsSheet(
    initialConfig: ReminderConfig,
    lang: String,
    onDismiss: () -> Unit,
    onSave: (ReminderConfig) -> Unit,
    onTestPing: (ReminderConfig) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler { onDismiss() }

    var draft by remember(initialConfig) { mutableStateOf(initialConfig) }
    var hasPermission by remember {
        mutableStateOf(ReminderNotificationHelper.hasNotificationPermission(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            draft = draft.copy(enabled = true)
        }
    }

    var editingTimeSlot by remember { mutableStateOf<Int?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = Strings.get(lang, "reminder.title"),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.get(lang, "reminder.title"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = Strings.get(lang, "reminder.enableDesc"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!hasPermission) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = Strings.get(lang, "reminder.permissionNeeded"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("grant_notification_permission_btn")
                            ) {
                                Text(Strings.get(lang, "reminder.grantPermission"))
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Strings.get(lang, "reminder.enable"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val preview = SpendingReminderScheduler.formatNextPingPreview(draft, lang)
                        if (draft.enabled && preview != null) {
                            Text(
                                text = "${Strings.get(lang, "reminder.nextPing")}: $preview",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Switch(
                        checked = draft.enabled,
                        onCheckedChange = { checked ->
                            if (checked && !hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                draft = draft.copy(enabled = checked)
                            }
                        },
                        modifier = Modifier.testTag("reminder_enable_switch")
                    )
                }
            }

            // Frequency selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = Strings.get(lang, "reminder.frequency"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = draft.frequency == ReminderFrequency.DAILY,
                        onClick = { draft = draft.copy(frequency = ReminderFrequency.DAILY) },
                        label = { Text(Strings.get(lang, "reminder.freqDaily")) },
                        modifier = Modifier.testTag("reminder_freq_daily")
                    )
                    FilterChip(
                        selected = draft.frequency == ReminderFrequency.SPECIFIC_DAYS,
                        onClick = { draft = draft.copy(frequency = ReminderFrequency.SPECIFIC_DAYS) },
                        label = { Text(Strings.get(lang, "reminder.freqSpecificDays")) },
                        modifier = Modifier.testTag("reminder_freq_specific")
                    )
                    FilterChip(
                        selected = draft.frequency == ReminderFrequency.EVERY_N_DAYS,
                        onClick = { draft = draft.copy(frequency = ReminderFrequency.EVERY_N_DAYS) },
                        label = { Text(Strings.get(lang, "reminder.freqEveryNDays")) },
                        modifier = Modifier.testTag("reminder_freq_interval")
                    )
                }
            }

            // Specific days preferences
            if (draft.frequency == ReminderFrequency.SPECIFIC_DAYS) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = Strings.get(lang, "reminder.daysPreference"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val orderedDays = listOf(
                            Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
                            Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            orderedDays.forEach { calDay ->
                                val selected = calDay in draft.daysOfWeek
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected && draft.daysOfWeek.size > 1) {
                                            draft.daysOfWeek - calDay
                                        } else {
                                            draft.daysOfWeek + calDay
                                        }
                                        draft = draft.copy(daysOfWeek = next)
                                    },
                                    label = { Text(Strings.dayShortLabel(lang, calDay)) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                draft = draft.copy(
                                    daysOfWeek = setOf(
                                        Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
                                        Calendar.THURSDAY, Calendar.FRIDAY
                                    )
                                )
                            }) {
                                Text(Strings.get(lang, "reminder.presetWeekdays"))
                            }
                            TextButton(onClick = {
                                draft = draft.copy(
                                    daysOfWeek = setOf(Calendar.SATURDAY, Calendar.SUNDAY)
                                )
                            }) {
                                Text(Strings.get(lang, "reminder.presetWeekends"))
                            }
                            TextButton(onClick = {
                                draft = draft.copy(daysOfWeek = orderedDays.toSet())
                            }) {
                                Text(Strings.get(lang, "reminder.presetAllDays"))
                            }
                        }
                    }
                }
            }

            // Every N days interval stepper
            if (draft.frequency == ReminderFrequency.EVERY_N_DAYS) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Strings.get(lang, "reminder.everyNDaysLabel")
                                    .replace("{n}", draft.intervalDays.toString()),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    draft = draft.copy(intervalDays = (draft.intervalDays - 1).coerceIn(2, 30))
                                }
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease interval")
                            }
                            Text(
                                text = "${draft.intervalDays}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    draft = draft.copy(intervalDays = (draft.intervalDays + 1).coerceIn(2, 30))
                                }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase interval")
                            }
                        }
                        Slider(
                            value = draft.intervalDays.toFloat(),
                            onValueChange = { draft = draft.copy(intervalDays = it.roundToInt().coerceIn(2, 30)) },
                            valueRange = 2f..30f
                        )
                    }
                }
            }

            // Time preference(s)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = Strings.get(lang, "reminder.timePrimary"),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { editingTimeSlot = 1 },
                            modifier = Modifier.testTag("reminder_primary_time_btn")
                        ) {
                            Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(FormatUtils.formatTimeDisplay(draft.hour, draft.minute))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Strings.get(lang, "reminder.timeSecondaryEnable"),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = draft.secondTimeEnabled,
                            onCheckedChange = { draft = draft.copy(secondTimeEnabled = it) }
                        )
                    }

                    if (draft.secondTimeEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.width(34.dp))
                            Text(
                                text = Strings.get(lang, "reminder.timeSecondary"),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { editingTimeSlot = 2 },
                                modifier = Modifier.testTag("reminder_secondary_time_btn")
                            ) {
                                Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(FormatUtils.formatTimeDisplay(draft.secondHour, draft.secondMinute))
                            }
                        }
                    }
                }
            }

            // Smart skip if already logged today
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Strings.get(lang, "reminder.skipIfLogged"),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = Strings.get(lang, "reminder.skipIfLoggedDesc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = draft.skipIfLoggedToday,
                        onCheckedChange = { draft = draft.copy(skipIfLoggedToday = it) }
                    )
                }
            }

            OutlinedTextField(
                value = draft.customMessage,
                onValueChange = { draft = draft.copy(customMessage = it.take(160)) },
                label = { Text(Strings.get(lang, "reminder.customMessage")) },
                placeholder = { Text(Strings.get(lang, "reminder.customMessagePlaceholder")) },
                singleLine = false,
                maxLines = 2,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedButton(
                onClick = {
                    if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onTestPing(draft)
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("reminder_test_ping_button")
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(Strings.get(lang, "reminder.testPing"))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
                Button(
                    onClick = {
                        onSave(draft)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("reminder_save_button")
                ) {
                    Text(Strings.get(lang, "modal.save"))
                }
            }
        }
    }

    val activeSlot = editingTimeSlot
    if (activeSlot != null) {
        val initialHour = if (activeSlot == 2) draft.secondHour else draft.hour
        val initialMin = if (activeSlot == 2) draft.secondMinute else draft.minute
        val timePickerState = rememberTimePickerState(
            initialHour = initialHour,
            initialMinute = initialMin,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { editingTimeSlot = null },
            title = {
                Text(
                    if (activeSlot == 2) Strings.get(lang, "reminder.timeSecondary")
                    else Strings.get(lang, "reminder.timePrimary")
                )
            },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        draft = if (activeSlot == 2) {
                            draft.copy(
                                secondHour = timePickerState.hour,
                                secondMinute = timePickerState.minute
                            )
                        } else {
                            draft.copy(
                                hour = timePickerState.hour,
                                minute = timePickerState.minute
                            )
                        }
                        editingTimeSlot = null
                    }
                ) {
                    Text(Strings.get(lang, "modal.done"))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTimeSlot = null }) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        )
    }
}
