package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.CategoryDoc
import com.example.model.TransactionDoc
import com.example.ui.theme.LocalSemanticColors
import com.example.util.FormatUtils
import com.example.util.Strings
import com.example.viewmodel.BudgetSnapshot
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun SpendingSheet(
    snapshot: BudgetSnapshot,
    prefilledCatId: String?,
    prefilledSubId: String?,
    editingTx: TransactionDoc?,
    lang: String,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSave: (amount: Double, name: String, catId: String, subId: String, date: String, time: String) -> Unit,
    onCreateSubAndSave: (catId: String, subName: String, orderIdx: Long, amount: Double, txName: String, date: String, time: String) -> Unit,
    onDelete: (TransactionDoc) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler { onDismiss() }

    val activeCats = remember(snapshot.categories) { snapshot.activeCategories }
    val initialCatId = editingTx?.categoryId
        ?: prefilledCatId?.takeIf { id -> activeCats.any { it.id == id } }
        ?: snapshot.prefs.lastCategoryId.takeIf { id -> activeCats.any { it.id == id } }
        ?: activeCats.firstOrNull()?.id
        ?: ""

    var selectedCatId by remember(initialCatId) { mutableStateOf(initialCatId) }
    val subsForSelectedCat = remember(selectedCatId, snapshot.subcategories) {
        snapshot.activeSubcategoriesFor(selectedCatId)
    }
    val initialSubId = editingTx?.subcategoryId
        ?: prefilledSubId?.takeIf { id -> subsForSelectedCat.any { it.id == id } }
        ?: snapshot.prefs.lastSubcategoryId.takeIf { id -> subsForSelectedCat.any { it.id == id } }
        ?: subsForSelectedCat.firstOrNull()?.id
        ?: ""

    var selectedSubId by remember(selectedCatId) {
        mutableStateOf(
            if (subsForSelectedCat.any { it.id == initialSubId }) initialSubId
            else subsForSelectedCat.firstOrNull()?.id ?: ""
        )
    }

    var amountText by remember(editingTx) {
        mutableStateOf(if (editingTx != null) FormatUtils.formatAmountInput(editingTx.amount) else "")
    }
    var nameText by remember(editingTx) { mutableStateOf(editingTx?.name ?: "") }
    var dateStr by remember(editingTx) { mutableStateOf(editingTx?.date ?: FormatUtils.getLocalDateString()) }
    var timeStr by remember(editingTx) { mutableStateOf(editingTx?.time ?: FormatUtils.getLocalTimeString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var catExpanded by remember { mutableStateOf(false) }
    var subExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCreateSubPrompt by remember { mutableStateOf(false) }
    var newSubNameText by remember { mutableStateOf("") }

    val recentChips = remember(snapshot.transactions, snapshot.categories, snapshot.subcategories, lang) {
        snapshot.recentSubChips(lang)
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingTx == null) Strings.get(lang, "modal.addSpending")
                else Strings.get(lang, "modal.editSpending"),
                style = MaterialTheme.typography.headlineSmallEmphasized
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    errorMsg = null
                },
                label = { Text(Strings.get(lang, "modal.amount")) },
                placeholder = { Text("0") },
                suffix = { Text("₫", fontWeight = FontWeight.Bold) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("spending_amount_input")
            )

            if (recentChips.isNotEmpty() && editingTx == null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    recentChips.forEach { chip ->
                        ExtraSmallPresetButton(
                            label = "${chip.categoryName} · ${chip.subcategoryName}",
                            onClick = {
                                selectedCatId = chip.categoryId
                                selectedSubId = chip.subcategoryId
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it.take(100) },
                label = { Text(Strings.get(lang, "modal.name")) },
                placeholder = { Text(Strings.get(lang, "modal.namePlaceholder")) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("spending_name_input")
            )

            ExposedDropdownMenuBox(
                expanded = catExpanded,
                onExpandedChange = { catExpanded = !catExpanded }
            ) {
                val catDisplay = activeCats.firstOrNull { it.id == selectedCatId }?.displayName(lang)
                    ?: Strings.get(lang, "modal.selectCategory")
                OutlinedTextField(
                    value = catDisplay,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(Strings.get(lang, "modal.category")) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = catExpanded,
                    onDismissRequest = { catExpanded = false }
                ) {
                    activeCats.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.displayName(lang)) },
                            onClick = {
                                selectedCatId = cat.id
                                selectedSubId = snapshot.activeSubcategoriesFor(cat.id).firstOrNull()?.id ?: ""
                                catExpanded = false
                            }
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = subExpanded,
                onExpandedChange = { subExpanded = !subExpanded }
            ) {
                val subDisplay = subsForSelectedCat.firstOrNull { it.id == selectedSubId }?.displayName(lang)
                    ?: Strings.get(lang, "modal.selectSubcategory")
                OutlinedTextField(
                    value = subDisplay,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(Strings.get(lang, "modal.subcategory")) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subExpanded) },
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = subExpanded,
                    onDismissRequest = { subExpanded = false }
                ) {
                    subsForSelectedCat.forEach { sub ->
                        DropdownMenuItem(
                            text = { Text(sub.displayName(lang)) },
                            onClick = {
                                selectedSubId = sub.id
                                subExpanded = false
                            }
                        )
                    }
                    if (selectedCatId.isNotBlank()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "+ ${Strings.get(lang, "prompt.createSubcategory")}",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLargeEmphasized
                                )
                            },
                            onClick = {
                                subExpanded = false
                                showCreateSubPrompt = true
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(dateStr)
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(timeStr)
                }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editingTx != null) {
                    OutlinedButton(
                        onClick = { onDelete(editingTx) },
                        enabled = !isMutating,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .heightIn(min = ButtonDefaults.MediumContainerHeight)
                            .testTag("spending_delete_btn")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = Strings.get(lang, "modal.delete"))
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
                Button(
                    onClick = {
                        val parsed = FormatUtils.parseAmount(amountText)
                        when {
                            parsed == null || parsed <= 0.0 -> errorMsg = Strings.get(lang, "validation.amountRequired")
                            selectedCatId.isBlank() -> errorMsg = Strings.get(lang, "validation.categoryRequired")
                            selectedSubId.isBlank() -> showCreateSubPrompt = true
                            else -> onSave(parsed, nameText, selectedCatId, selectedSubId, dateStr, timeStr)
                        }
                    },
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                        .testTag("spending_save_btn")
                ) {
                    Text(Strings.get(lang, "modal.save"), style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ms = dateState.selectedDateMillis
                        if (ms != null) {
                            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = ms
                            }
                            dateStr = FormatUtils.getLocalDateString(cal)
                        }
                        showDatePicker = false
                    },
                    shapes = ButtonDefaults.shapes()
                ) { Text(Strings.get(lang, "modal.done")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        ) { DatePicker(state = dateState) }
    }

    if (showTimePicker) {
        val parts = timeStr.split(":")
        val tpState = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 12,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    Strings.get(lang, "modal.time"),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        timeStr = FormatUtils.formatTimeDisplay(tpState.hour, tpState.minute)
                        showTimePicker = false
                    },
                    shapes = ButtonDefaults.shapes()
                ) { Text(Strings.get(lang, "modal.done")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showTimePicker = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        )
    }

    if (showCreateSubPrompt) {
        AlertDialog(
            onDismissRequest = { showCreateSubPrompt = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    Strings.get(lang, "prompt.createSubcategory"),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Strings.get(lang, "prompt.subcategoryNeeded"), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = newSubNameText,
                        onValueChange = { newSubNameText = it.take(60) },
                        label = { Text(Strings.get(lang, "prompt.subcategoryName")) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newSubNameText.trim()
                        val parsed = FormatUtils.parseAmount(amountText) ?: 0.0
                        if (clean.isNotEmpty() && selectedCatId.isNotBlank() && parsed > 0.0) {
                            showCreateSubPrompt = false
                            onCreateSubAndSave(
                                selectedCatId,
                                clean,
                                subsForSelectedCat.size.toLong(),
                                parsed,
                                nameText,
                                dateStr,
                                timeStr
                            )
                        }
                    },
                    shapes = ButtonDefaults.shapes()
                ) { Text(Strings.get(lang, "prompt.addSubcategory")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreateSubPrompt = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun LimitSheet(
    title: String,
    spentThisMonth: Double,
    currentLimit: Double?,
    canRestoreAuto: Boolean,
    autoPct: Double,
    monthlyIncome: Double?,
    subLimitExceedsParentWarning: String?,
    lang: String,
    onDismiss: () -> Unit,
    onSave: (Double?) -> Unit,
    onRestoreAuto: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler { onDismiss() }

    var input by remember(currentLimit) {
        mutableStateOf(if (currentLimit != null && currentLimit > 0) FormatUtils.formatAmountInput(currentLimit) else "")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineSmallEmphasized)
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(Strings.get(lang, "limit.currentSpent"), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        FormatUtils.formatCurrency(spentThisMonth),
                        style = MaterialTheme.typography.titleSmallEmphasized
                    )
                }
            }

            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    errorMsg = null
                },
                label = { Text(Strings.get(lang, "main.limit")) },
                suffix = { Text("₫") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            )

            Text(Strings.get(lang, "limit.quickPresets"), style = MaterialTheme.typography.labelLargeEmphasized)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val presets = if ((monthlyIncome ?: 0.0) > 0.0) {
                    listOf(10, 20, 30, 50).map { pct ->
                        "$pct%" to (monthlyIncome!! * pct / 100.0)
                    }
                } else {
                    listOf(500_000.0, 1_000_000.0, 2_000_000.0, 5_000_000.0).map { v ->
                        FormatUtils.formatCurrency(v) to v
                    }
                }
                presets.forEach { (label, valAmt) ->
                    ExtraSmallPresetButton(
                        label = label,
                        onClick = { input = FormatUtils.formatAmountInput(valAmt) }
                    )
                }
            }

            if (canRestoreAuto && monthlyIncome != null && monthlyIncome > 0.0) {
                OutlinedButton(
                    onClick = onRestoreAuto,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        Strings.get(lang, "limit.restoreAuto")
                            .replace("{pct}", autoPct.toInt().toString())
                    )
                }
            }

            if (subLimitExceedsParentWarning != null) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = LocalSemanticColors.current.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = LocalSemanticColors.current.onWarningContainer
                        )
                        Text(
                            subLimitExceedsParentWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalSemanticColors.current.onWarningContainer
                        )
                    }
                }
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (currentLimit != null && currentLimit > 0.0) {
                    OutlinedButton(
                        onClick = { onSave(null) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight)
                    ) {
                        Text(Strings.get(lang, "limit.clear"))
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) { Text(Strings.get(lang, "modal.cancel")) }
                Button(
                    onClick = {
                        val parsed = FormatUtils.parseAmount(input)
                        if (parsed == null || parsed <= 0.0) {
                            errorMsg = Strings.get(lang, "validation.amountRequired")
                        } else {
                            onSave(parsed)
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) { Text(Strings.get(lang, "modal.save"), style = MaterialTheme.typography.labelLargeEmphasized) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IncomeSheet(
    currentIncome: Double?,
    lang: String,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler { onDismiss() }

    val hasExisting = (currentIncome ?: 0.0) > 0.0
    var addMode by remember(hasExisting) { mutableStateOf(hasExisting) }
    var input by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedInput = FormatUtils.parseAmount(input) ?: 0.0
    val resultingIncome = if (addMode && hasExisting) (currentIncome ?: 0.0) + parsedInput else parsedInput

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(Strings.get(lang, "overspend.addIncome"), style = MaterialTheme.typography.headlineSmallEmphasized)

            if (hasExisting) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(Strings.get(lang, "income.currentLabel"), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            FormatUtils.formatCurrency(currentIncome),
                            style = MaterialTheme.typography.titleSmallEmphasized
                        )
                    }
                }
                ConnectedToggleGroup(
                    options = listOf(
                        ConnectedToggleOption(
                            value = true,
                            label = Strings.get(lang, "income.modeAdd")
                        ),
                        ConnectedToggleOption(
                            value = false,
                            label = Strings.get(lang, "income.modeReplace")
                        )
                    ),
                    selected = addMode,
                    onSelected = { addMode = it },
                    equalWidth = true
                )
            }

            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    errorMsg = null
                },
                label = { Text(Strings.get(lang, "autoBudget.income")) },
                suffix = { Text("₫") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("income_amount_input")
            )

            if (parsedInput > 0.0) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            Strings.get(lang, "income.ResultLabel"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            FormatUtils.formatCurrency(resultingIncome),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) { Text(Strings.get(lang, "modal.cancel")) }
                Button(
                    onClick = {
                        if (resultingIncome <= 0.0) {
                            errorMsg = Strings.get(lang, "validation.incomeRequired")
                        } else {
                            onSave(resultingIncome)
                        }
                    },
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                        .testTag("income_save_btn")
                ) { Text(Strings.get(lang, "modal.save"), style = MaterialTheme.typography.labelLargeEmphasized) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AutoBudgetSheet(
    currentIncome: Double?,
    categories: List<CategoryDoc>,
    lang: String,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSave: (income: Double, pcts: Map<String, Double>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler { onDismiss() }

    var incomeInput by remember(currentIncome) {
        mutableStateOf(if ((currentIncome ?: 0.0) > 0.0) FormatUtils.formatAmountInput(currentIncome) else "")
    }
    val pctMap = remember(categories) {
        mutableStateMapOf<String, String>().apply {
            categories.forEach { cat ->
                val v = if (cat.percentage % 1.0 == 0.0) cat.percentage.toInt().toString() else cat.percentage.toString()
                put(cat.id, v)
            }
        }
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedIncome = FormatUtils.parseAmount(incomeInput) ?: 0.0
    val numericPcts = categories.associate { it.id to (pctMap[it.id]?.replace(',', '.')?.toDoubleOrNull() ?: 0.0) }
    val totalPct = numericPcts.values.sum()
    val validSum = abs(totalPct - 100.0) < 0.01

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(Strings.get(lang, "autoBudget.title"), style = MaterialTheme.typography.headlineSmallEmphasized)

            OutlinedTextField(
                value = incomeInput,
                onValueChange = {
                    incomeInput = it
                    errorMsg = null
                },
                label = { Text(Strings.get(lang, "autoBudget.income")) },
                suffix = { Text("₫") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            )

            Text(Strings.get(lang, "autoBudget.assignPercent"), style = MaterialTheme.typography.titleSmallEmphasized)

            categories.forEach { cat ->
                val pctVal = numericPcts[cat.id] ?: 0.0
                val previewAmt = if (parsedIncome > 0.0) parsedIncome * pctVal / 100.0 else 0.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cat.displayName(lang), style = MaterialTheme.typography.bodyMediumEmphasized)
                        Text(
                            FormatUtils.formatCurrency(previewAmt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = pctMap[cat.id] ?: "0",
                        onValueChange = {
                            pctMap[cat.id] = it.take(6)
                            errorMsg = null
                        },
                        suffix = { Text("%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.width(104.dp)
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (validSum) LocalSemanticColors.current.successContainer
                else MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        Strings.get(lang, "autoBudget.totalPercent"),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = if (validSum) LocalSemanticColors.current.onSuccessContainer
                        else MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "${totalPct.toInt()}%",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = if (validSum) LocalSemanticColors.current.onSuccessContainer
                        else MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) { Text(Strings.get(lang, "modal.cancel")) }
                Button(
                    onClick = {
                        when {
                            parsedIncome <= 0.0 -> errorMsg = Strings.get(lang, "validation.incomeRequired")
                            !validSum -> errorMsg = Strings.get(lang, "autoBudget.mustEqual100")
                            else -> onSave(parsedIncome, numericPcts)
                        }
                    },
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) { Text(Strings.get(lang, "autoBudget.saveBudget"), style = MaterialTheme.typography.labelLargeEmphasized) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonthTransitionSheet(
    prevMonth: String,
    newMonth: String,
    prevIncome: Double?,
    unusedBudget: Double,
    prevAutoBudgeting: Boolean,
    lang: String,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (rolloverChoice: String, newIncome: Double?, limitStrategy: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler { onDismiss() }

    var rolloverChoice by remember { mutableStateOf("rollover") }
    var newIncomeInput by remember(prevIncome) {
        mutableStateOf(if ((prevIncome ?: 0.0) > 0.0) FormatUtils.formatAmountInput(prevIncome) else "")
    }
    var limitStrategy by remember(prevAutoBudgeting) {
        mutableStateOf(if (prevAutoBudgeting) "recalculate" else "keep")
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(Strings.get(lang, "monthly.startPrompt"), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                text = "${FormatUtils.formatMonthLabel(prevMonth, lang)} -> ${FormatUtils.formatMonthLabel(newMonth, lang)}",
                style = MaterialTheme.typography.bodyMediumEmphasized,
                color = MaterialTheme.colorScheme.primary
            )

            if (unusedBudget > 0.0) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(Strings.get(lang, "monthly.unusedBudget"), style = MaterialTheme.typography.labelLargeEmphasized)
                        Text(
                            FormatUtils.formatCurrency(unusedBudget),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = LocalSemanticColors.current.success
                        )
                        SelectableRadioRow(
                            selected = rolloverChoice == "rollover",
                            title = Strings.get(lang, "monthly.rollover"),
                            subtitle = Strings.get(lang, "monthly.rolloverDesc"),
                            onClick = { rolloverChoice = "rollover" }
                        )
                        SelectableRadioRow(
                            selected = rolloverChoice == "historical",
                            title = Strings.get(lang, "monthly.historicalOnly"),
                            subtitle = Strings.get(lang, "monthly.historicalOnlyDesc"),
                            onClick = { rolloverChoice = "historical" }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = newIncomeInput,
                onValueChange = { newIncomeInput = it },
                label = { Text(Strings.get(lang, "monthly.enterIncome")) },
                suffix = { Text("₫") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            )

            Text(Strings.get(lang, "monthly.limitStrategy"), style = MaterialTheme.typography.titleSmallEmphasized)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "recalculate" to Strings.get(lang, "monthly.strategyRecalc"),
                    "keep" to Strings.get(lang, "monthly.strategyKeep"),
                    "disable" to Strings.get(lang, "monthly.strategyDisable")
                ).forEach { (key, label) ->
                    SelectableRadioRow(
                        selected = limitStrategy == key,
                        title = label,
                        onClick = { limitStrategy = key }
                    )
                }
            }

            Button(
                onClick = {
                    val inc = FormatUtils.parseAmount(newIncomeInput)
                    onConfirm(rolloverChoice, inc, limitStrategy)
                },
                enabled = !isMutating,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ButtonDefaults.MediumContainerHeight)
            ) {
                Text(Strings.get(lang, "monthly.continue"), style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    }
}

