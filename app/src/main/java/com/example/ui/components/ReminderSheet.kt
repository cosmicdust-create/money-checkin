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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ReminderConfig
import com.example.model.ReminderFrequency
import com.example.notifications.ReminderNotificationHelper
import com.example.notifications.SpendingReminderScheduler
import com.example.util.FormatUtils
import com.example.util.Strings
import java.util.Calendar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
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
                    shape = MaterialTheme.shapes.large,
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
                        style = MaterialTheme.typography.headlineSmallEmphasized,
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
                    shape = MaterialTheme.shapes.large,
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
                                shapes = ButtonDefaults.shapes(),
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
                shape = MaterialTheme.shapes.largeIncreased,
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
                            style = MaterialTheme.typography.titleSmallEmphasized,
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

            // Frequency selector (M3E Connected Button Group)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = Strings.get(lang, "reminder.frequency"),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
                ConnectedToggleGroup(
                    options = listOf(
                        ConnectedToggleOption(
                            value = ReminderFrequency.DAILY,
                            label = Strings.get(lang, "reminder.freqDaily"),
                            testTag = "reminder_freq_daily"
                        ),
                        ConnectedToggleOption(
                            value = ReminderFrequency.SPECIFIC_DAYS,
                            label = Strings.get(lang, "reminder.freqSpecificDays"),
                            testTag = "reminder_freq_specific"
                        ),
                        ConnectedToggleOption(
                            value = ReminderFrequency.EVERY_N_DAYS,
                            label = Strings.get(lang, "reminder.freqEveryNDays"),
                            testTag = "reminder_freq_interval"
                        )
                    ),
                    selected = draft.frequency,
                    onSelected = { draft = draft.copy(frequency = it) },
                    equalWidth = false
                )
            }

            // Specific days preferences (multi-select FilterChips with Check icon + M3E Extra Small preset actions)
            if (draft.frequency == ReminderFrequency.SPECIFIC_DAYS) {
                Surface(
                    shape = MaterialTheme.shapes.largeIncreased,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = Strings.get(lang, "reminder.daysPreference"),
                            style = MaterialTheme.typography.labelLargeEmphasized,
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
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                                            )
                                        }
                                    } else null,
                                    label = { Text(Strings.dayShortLabel(lang, calDay)) }
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExtraSmallPresetButton(
                                label = Strings.get(lang, "reminder.presetWeekdays"),
                                onClick = {
                                    draft = draft.copy(
                                        daysOfWeek = setOf(
                                            Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
                                            Calendar.THURSDAY, Calendar.FRIDAY
                                        )
                                    )
                                }
                            )
                            ExtraSmallPresetButton(
                                label = Strings.get(lang, "reminder.presetWeekends"),
                                onClick = {
                                    draft = draft.copy(
                                        daysOfWeek = setOf(Calendar.SATURDAY, Calendar.SUNDAY)
                                    )
                                }
                            )
                            ExtraSmallPresetButton(
                                label = Strings.get(lang, "reminder.presetAllDays"),
                                onClick = {
                                    draft = draft.copy(daysOfWeek = orderedDays.toSet())
                                }
                            )
                        }
                    }
                }
            }

            // Every N days interval stepper
            if (draft.frequency == ReminderFrequency.EVERY_N_DAYS) {
                Surface(
                    shape = MaterialTheme.shapes.largeIncreased,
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
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    draft = draft.copy(intervalDays = (draft.intervalDays - 1).coerceIn(2, 30))
                                },
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease interval")
                            }
                            Text(
                                text = "${draft.intervalDays}",
                                style = MaterialTheme.typography.titleMediumEmphasized
                            )
                            IconButton(
                                onClick = {
                                    draft = draft.copy(intervalDays = (draft.intervalDays + 1).coerceIn(2, 30))
                                },
                                shapes = IconButtonDefaults.shapes()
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
                shape = MaterialTheme.shapes.largeIncreased,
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
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { editingTimeSlot = 1 },
                            shapes = ButtonDefaults.shapes(),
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
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { editingTimeSlot = 2 },
                                shapes = ButtonDefaults.shapes(),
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
                shape = MaterialTheme.shapes.largeIncreased,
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
                            style = MaterialTheme.typography.titleSmallEmphasized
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
                shape = MaterialTheme.shapes.large,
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
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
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
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
                Button(
                    onClick = {
                        onSave(draft)
                        onDismiss()
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                        .testTag("reminder_save_button")
                ) {
                    Text(Strings.get(lang, "modal.save"), style = MaterialTheme.typography.labelLargeEmphasized)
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
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    if (activeSlot == 2) Strings.get(lang, "reminder.timeSecondary")
                    else Strings.get(lang, "reminder.timePrimary"),
                    style = MaterialTheme.typography.headlineSmallEmphasized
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
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(Strings.get(lang, "modal.done"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingTimeSlot = null },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        )
    }
}

