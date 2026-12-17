package com.example.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppTab
import com.example.model.EntryMethod
import com.example.model.SwipeGestureMode
import com.example.ui.components.AutoBudgetSheet
import com.example.ui.components.CategoryManagerSheet
import com.example.ui.components.IncomeSheet
import com.example.ui.components.LimitSheet
import com.example.ui.components.MonthTransitionSheet
import com.example.ui.components.OnboardingOverlay
import com.example.ui.components.ReminderSettingsSheet
import com.example.ui.components.SpendingSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.util.FormatUtils
import com.example.util.Strings
import com.example.viewmodel.ActiveSheet
import com.example.viewmodel.BudgetSnapshot
import com.example.viewmodel.BudgetUiState
import com.example.viewmodel.MainViewModel

@Composable
fun MoneyCheckInApp(
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val viewingMonth by viewModel.viewingMonth.collectAsStateWithLifecycle()
    val activeSheet by viewModel.activeSheet.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val pendingNotificationTrigger by viewModel.pendingOpenSpendFromNotification.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()
    val isDownloadingUpdate by viewModel.isDownloadingUpdate.collectAsStateWithLifecycle()
    val updateDownloadProgress by viewModel.updateDownloadProgress.collectAsStateWithLifecycle()
    val pendingApkFile by viewModel.pendingApkFile.collectAsStateWithLifecycle()
    val updateCheckStatus by viewModel.updateCheckStatus.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    when (val state = uiState) {
        is BudgetUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is BudgetUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(onClick = onSignOut) {
                        Text("Sign out")
                    }
                }
            }
        }
        is BudgetUiState.Success -> {
            val snapshot = state.snapshot
            val lang = snapshot.prefs.language

            LaunchedEffect(snapshot, pendingNotificationTrigger) {
                viewModel.checkNaturalMonthTransition(snapshot)
                viewModel.consumeNotificationAddSpendingTrigger(snapshot)
            }

            LaunchedEffect(snapshot.prefs.autoCheckUpdates, snapshot.prefs.updateFeedUrl, lang) {
                viewModel.autoFetchUpdatesIfNeeded(snapshot.prefs, lang)
            }

            LaunchedEffect(viewModel, lang) {
                viewModel.snackbarEvents.collect { event ->
                    val res = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = if (event.undoTransaction != null) Strings.get(lang, "snack.undo") else null,
                        duration = SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed && event.undoTransaction != null) {
                        viewModel.undoDeleteSpending(event.undoTransaction, lang)
                    }
                }
            }

            if (snapshot.userSettings == null || !snapshot.userSettings.onboardingComplete) {
                OnboardingOverlay(
                    currentLanguage = lang,
                    currentEntryMethod = snapshot.prefs.entryMethod,
                    isMutating = isMutating,
                    onLanguageSelected = { viewModel.setLanguage(it) },
                    onEntryMethodSelected = { viewModel.setEntryMethod(it) },
                    onComplete = { choice, auto -> viewModel.completeOnboarding(choice, auto) }
                )
            } else {
                MainAuthenticatedScaffold(
                    snapshot = snapshot,
                    selectedTab = selectedTab,
                    viewingMonth = viewingMonth,
                    activeSheet = activeSheet,
                    isMutating = isMutating,
                    availableUpdate = availableUpdate,
                    isCheckingUpdates = isCheckingUpdates,
                    isDownloadingUpdate = isDownloadingUpdate,
                    updateDownloadProgress = updateDownloadProgress,
                    hasPendingApk = pendingApkFile != null,
                    updateCheckStatus = updateCheckStatus,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel,
                    onSignOut = onSignOut
                )
                val update = availableUpdate
                if (showUpdateDialog && update != null) {
                    AlertDialog(
                        onDismissRequest = { if (!isDownloadingUpdate) viewModel.dismissUpdateBanner() },
                        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null) },
                        title = {
                            Text(Strings.get(lang, "updates.availableTitle").replace("{ver}", update.latestVersionName))
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (update.releaseNotes.isNotBlank()) {
                                    Text(update.releaseNotes, style = MaterialTheme.typography.bodyMedium)
                                }
                                if (isDownloadingUpdate) {
                                    if (updateDownloadProgress != null) {
                                        val pct = ((updateDownloadProgress ?: 0f) * 100).toInt().coerceIn(0, 100)
                                        LinearProgressIndicator(
                                            progress = { (updateDownloadProgress ?: 0f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            Strings.get(lang, "updates.downloadingPct").replace("{pct}", pct.toString()),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(
                                            Strings.get(lang, "updates.downloading"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    Text(
                                        Strings.get(lang, "updates.complianceNote"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = !isDownloadingUpdate,
                                onClick = {
                                    if (pendingApkFile != null) {
                                        viewModel.installDownloadedApk(lang)
                                    } else {
                                        viewModel.downloadAndInstallUpdate(update, lang)
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                                Text(
                                    if (pendingApkFile != null) " ${Strings.get(lang, "updates.installReadyBtn")}"
                                    else " ${Strings.get(lang, "updates.downloadBtn")}"
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !isDownloadingUpdate,
                                onClick = { viewModel.dismissUpdateBanner() }
                            ) {
                                Text(Strings.get(lang, "modal.close"))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MainAuthenticatedScaffold(
    snapshot: BudgetSnapshot,
    selectedTab: AppTab,
    viewingMonth: String?,
    activeSheet: ActiveSheet?,
    isMutating: Boolean,
    availableUpdate: com.example.model.UpdateInfo?,
    isCheckingUpdates: Boolean,
    isDownloadingUpdate: Boolean,
    updateDownloadProgress: Float?,
    hasPendingApk: Boolean,
    updateCheckStatus: String?,
    snackbarHostState: SnackbarHostState,
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    val lang = snapshot.prefs.language
    val currentMonth = snapshot.effectiveMonth()
    val activeMonth = viewingMonth?.takeIf { it.isNotBlank() && it <= currentMonth } ?: currentMonth

    val navItems = listOf(
        Triple(AppTab.MAIN, Icons.Rounded.Home, Strings.get(lang, "nav.main")),
        Triple(AppTab.DASHBOARD, Icons.Rounded.PieChart, Strings.get(lang, "nav.dashboard")),
        Triple(AppTab.HISTORY, Icons.Rounded.History, Strings.get(lang, "nav.history")),
        Triple(AppTab.SETTINGS, Icons.Rounded.Settings, Strings.get(lang, "nav.settings"))
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val showFab = selectedTab != AppTab.SETTINGS &&
            snapshot.prefs.entryMethod == EntryMethod.FLOATING &&
            snapshot.activeCategories.isNotEmpty()

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navItems.forEach { (tab, icon, label) ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (showFab && !useRail) {
                    ExtendedFloatingActionButton(
                        onClick = { viewModel.openSheet(ActiveSheet.AddSpending()) },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(Strings.get(lang, "fab.spend")) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_spend")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        header = {
                            if (showFab) {
                                ExtendedFloatingActionButton(
                                    onClick = { viewModel.openSheet(ActiveSheet.AddSpending()) },
                                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    text = { Text(Strings.get(lang, "fab.spend")) },
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 12.dp)
                                        .testTag("fab_spend_rail")
                                )
                            } else {
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    ) {
                        navItems.forEach { (tab, icon, label) ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                var dragDelta by remember { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(selectedTab, snapshot.prefs.swipeGesture, activeMonth, currentMonth) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { _, dragAmount -> dragDelta += dragAmount },
                                onDragEnd = {
                                    if (dragDelta > 140f) {
                                        if (snapshot.prefs.swipeGesture == SwipeGestureMode.MONTH && selectedTab == AppTab.MAIN) {
                                            viewModel.setViewingMonth(FormatUtils.shiftMonth(activeMonth, -1))
                                        } else {
                                            val idx = AppTab.entries.indexOf(selectedTab)
                                            if (idx > 0) viewModel.selectTab(AppTab.entries[idx - 1])
                                        }
                                    } else if (dragDelta < -140f) {
                                        if (snapshot.prefs.swipeGesture == SwipeGestureMode.MONTH && selectedTab == AppTab.MAIN) {
                                            val next = FormatUtils.shiftMonth(activeMonth, 1)
                                            if (next <= currentMonth) {
                                                viewModel.setViewingMonth(if (next == currentMonth) null else next)
                                            }
                                        } else {
                                            val idx = AppTab.entries.indexOf(selectedTab)
                                            if (idx < AppTab.entries.lastIndex) viewModel.selectTab(AppTab.entries[idx + 1])
                                        }
                                    }
                                    dragDelta = 0f
                                },
                                onDragCancel = { dragDelta = 0f }
                            )
                        },
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        when (selectedTab) {
                            AppTab.MAIN -> HomeScreen(
                                snapshot = snapshot,
                                activeMonth = activeMonth,
                                lang = lang,
                                onPrevMonth = {
                                    viewModel.setViewingMonth(FormatUtils.shiftMonth(activeMonth, -1))
                                },
                                onNextMonth = {
                                    val next = FormatUtils.shiftMonth(activeMonth, 1)
                                    viewModel.setViewingMonth(if (next >= currentMonth) null else next)
                                },
                                onBackToCurrent = { viewModel.setViewingMonth(null) },
                                onOpenIncome = { viewModel.openSheet(ActiveSheet.Income) },
                                onOpenDashboard = { viewModel.selectTab(AppTab.DASHBOARD) },
                                onOpenHistory = { viewModel.selectTab(AppTab.HISTORY) },
                                onOpenAutoBudget = { viewModel.openSheet(ActiveSheet.AutoBudget) },
                                onAutoBalanceLargest = { viewModel.autoBalanceToLargestCategory(snapshot, lang) },
                                onOpenCategoryManager = { viewModel.openSheet(ActiveSheet.CategoryManager) },
                                onOpenReminderSettings = { viewModel.openSheet(ActiveSheet.ReminderSettings) },
                                onAddSpending = { cId, sId ->
                                    viewModel.openSheet(ActiveSheet.AddSpending(cId, sId))
                                },
                                onOpenCatLimit = { cat -> viewModel.openSheet(ActiveSheet.SetCategoryLimit(cat)) },
                                onOpenSubLimit = { cat, sub -> viewModel.openSheet(ActiveSheet.SetSubcategoryLimit(cat, sub)) },
                                onReorderCategoryByDrag = { srcId, tgtId, before ->
                                    viewModel.reorderCategoryByDrag(snapshot, srcId, tgtId, before, lang)
                                },
                                onNestCategoryInto = { src, tgt, limAction, addPct ->
                                    viewModel.nestCategoryInto(snapshot, src, tgt, limAction, addPct, lang)
                                },
                                onReorderSubcategoryByDrag = { srcSub, tgtCatId, tgtSubId, before ->
                                    viewModel.reorderSubcategoryByDrag(snapshot, srcSub, tgtCatId, tgtSubId, before, lang)
                                },
                                onReparentSubcategory = { sub, tgtCat ->
                                    viewModel.reparentSubcategory(snapshot, sub, tgtCat, lang)
                                },
                                onPromoteSubcategory = { sub ->
                                    viewModel.promoteSubcategoryToMain(snapshot, sub, lang)
                                },
                                onBlockedThirdLevel = {
                                    viewModel.showBlockedThirdLevelWarning(lang)
                                },
                                onRefreshFeedback = {}
                            )
                            AppTab.DASHBOARD -> DashboardScreen(
                                snapshot = snapshot,
                                activeMonth = activeMonth,
                                lang = lang,
                                onAddFirstSpending = {
                                    if (snapshot.activeCategories.isEmpty()) {
                                        viewModel.openSheet(ActiveSheet.CategoryManager)
                                    } else {
                                        viewModel.openSheet(ActiveSheet.AddSpending())
                                    }
                                }
                            )
                            AppTab.HISTORY -> HistoryScreen(
                                snapshot = snapshot,
                                lang = lang,
                                onEditTx = { tx -> viewModel.openSheet(ActiveSheet.AddSpending(editingTx = tx)) },
                                onDeleteTx = { tx -> viewModel.deleteSpending(tx, lang) }
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                snapshot = snapshot,
                                lang = lang,
                                onLanguageChange = { viewModel.setLanguage(it) },
                                onThemeChange = { viewModel.setThemeMode(it) },
                                onEntryMethodChange = { viewModel.setEntryMethod(it) },
                                onSwipeGestureChange = { viewModel.setSwipeGesture(it) },
                                onToggleAutoBudget = { viewModel.toggleAutoBudgeting(it) },
                                onOpenAutoBudgetEditor = { viewModel.openSheet(ActiveSheet.AutoBudget) },
                                onOpenCategoryManager = { viewModel.openSheet(ActiveSheet.CategoryManager) },
                                onOpenReminderSettings = { viewModel.openSheet(ActiveSheet.ReminderSettings) },
                                onExportJsonString = { viewModel.exportJson(snapshot) },
                                onExportCsvString = { viewModel.exportCsv(snapshot, lang) },
                                onImportJsonString = { viewModel.importJson(it, lang) },
                                onResetAllData = { viewModel.resetAllData(lang) },
                                onSimulateNewMonth = {
                                    val nextM = FormatUtils.shiftMonth(currentMonth, 1)
                                    viewModel.openSheet(ActiveSheet.MonthTransition(currentMonth, nextM))
                                },
                                availableUpdate = availableUpdate,
                                isCheckingUpdates = isCheckingUpdates,
                                isDownloadingUpdate = isDownloadingUpdate,
                                updateDownloadProgress = updateDownloadProgress,
                                hasPendingApk = hasPendingApk,
                                updateCheckStatus = updateCheckStatus,
                                onToggleAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                                onSaveUpdateFeedUrl = { viewModel.setUpdateFeedUrl(it, lang) },
                                onDownloadAndInstallUpdate = { viewModel.downloadAndInstallUpdate(it, lang) },
                                onInstallDownloadedApk = { viewModel.installDownloadedApk(lang) },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Bottom Sheets / Dialogs
    when (activeSheet) {
        is ActiveSheet.AddSpending -> SpendingSheet(
            snapshot = snapshot,
            prefilledCatId = activeSheet.prefilledCatId,
            prefilledSubId = activeSheet.prefilledSubId,
            editingTx = activeSheet.editingTx,
            lang = lang,
            isMutating = isMutating,
            onDismiss = { viewModel.closeSheet() },
            onSave = { amount, name, catId, subId, date, time ->
                viewModel.saveSpending(
                    editingTx = activeSheet.editingTx,
                    amount = amount,
                    name = name,
                    categoryId = catId,
                    subcategoryId = subId,
                    date = date,
                    time = time,
                    lang = lang,
                    onDone = { viewModel.closeSheet() }
                )
            },
            onCreateSubAndSave = { catId, subName, orderIdx, amount, txName, date, time ->
                viewModel.createSubcategoryAndSaveSpending(
                    categoryId = catId,
                    subName = subName,
                    orderIndex = orderIdx,
                    amount = amount,
                    txName = txName,
                    date = date,
                    time = time,
                    lang = lang,
                    onDone = { viewModel.closeSheet() }
                )
            },
            onDelete = { tx ->
                viewModel.deleteSpending(tx, lang) { viewModel.closeSheet() }
            }
        )
        is ActiveSheet.SetCategoryLimit -> {
            val cat = activeSheet.category
            val monthSpent = snapshot.transactions
                .filter { it.month == currentMonth && it.categoryId == cat.id }
                .sumOf { it.amount }
            LimitSheet(
                title = "${Strings.get(lang, "limit.title")} · ${cat.displayName(lang)}",
                spentThisMonth = monthSpent,
                currentLimit = cat.limitAmount,
                canRestoreAuto = snapshot.userSettings?.autoBudgeting == true && cat.percentage > 0.0,
                autoPct = cat.percentage,
                monthlyIncome = snapshot.userSettings?.monthlyIncome,
                subLimitExceedsParentWarning = null,
                lang = lang,
                onDismiss = { viewModel.closeSheet() },
                onSave = { amt ->
                    viewModel.setCategoryLimit(cat.id, amt, isAuto = false, lang = lang) { viewModel.closeSheet() }
                },
                onRestoreAuto = {
                    val inc = snapshot.userSettings?.monthlyIncome ?: 0.0
                    val autoAmt = inc * cat.percentage / 100.0
                    viewModel.setCategoryLimit(cat.id, autoAmt, isAuto = true, lang = lang) { viewModel.closeSheet() }
                }
            )
        }
        is ActiveSheet.SetSubcategoryLimit -> {
            val cat = activeSheet.category
            val sub = activeSheet.subcategory
            val monthSpent = snapshot.transactions
                .filter { it.month == currentMonth && it.subcategoryId == sub.id }
                .sumOf { it.amount }
            val otherSubsLimitSum = snapshot.activeSubcategoriesFor(cat.id)
                .filter { it.id != sub.id }
                .sumOf { it.limitAmount ?: 0.0 }
            val parentLim = cat.limitAmount
            val warn = if (parentLim != null && parentLim > 0.0 && otherSubsLimitSum + (sub.limitAmount ?: 0.0) > parentLim) {
                Strings.get(lang, "limit.subExceedWarn").replace("{parentLimit}", FormatUtils.formatCurrency(parentLim))
            } else null

            LimitSheet(
                title = "${Strings.get(lang, "limit.title")} · ${sub.displayName(lang)}",
                spentThisMonth = monthSpent,
                currentLimit = sub.limitAmount,
                canRestoreAuto = false,
                autoPct = 0.0,
                monthlyIncome = snapshot.userSettings?.monthlyIncome,
                subLimitExceedsParentWarning = warn,
                lang = lang,
                onDismiss = { viewModel.closeSheet() },
                onSave = { amt ->
                    viewModel.setSubcategoryLimit(sub.id, amt, lang) { viewModel.closeSheet() }
                },
                onRestoreAuto = {}
            )
        }
        is ActiveSheet.Income -> IncomeSheet(
            currentIncome = snapshot.userSettings?.monthlyIncome,
            lang = lang,
            isMutating = isMutating,
            onDismiss = { viewModel.closeSheet() },
            onSave = { newIncome ->
                viewModel.saveIncome(snapshot, newIncome, lang) { viewModel.closeSheet() }
            }
        )
        is ActiveSheet.AutoBudget -> AutoBudgetSheet(
            currentIncome = snapshot.userSettings?.monthlyIncome,
            categories = snapshot.activeCategories,
            lang = lang,
            isMutating = isMutating,
            onDismiss = { viewModel.closeSheet() },
            onSave = { income, pcts ->
                viewModel.saveAutoBudget(income, pcts, lang) { viewModel.closeSheet() }
            }
        )
        is ActiveSheet.CategoryManager -> CategoryManagerSheet(
            snapshot = snapshot,
            lang = lang,
            onDismiss = { viewModel.closeSheet() },
            onAddCategory = { name ->
                val nextOrder = (snapshot.categories.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
                viewModel.addCategory(name, nextOrder, lang)
            },
            onRenameCategory = { cat, newName -> viewModel.renameCategory(cat.id, newName, lang) },
            onAddSubcategory = { cat, name ->
                val nextOrder = (snapshot.allSubcategoriesFor(cat.id).maxOfOrNull { it.orderIndex } ?: -1L) + 1L
                viewModel.addSubcategory(cat.id, name, nextOrder, lang)
            },
            onRenameSubcategory = { sub, newName -> viewModel.renameSubcategory(sub.id, newName, lang) },
            onMoveCategoryStep = { list, idx, delta -> viewModel.moveCategoryStep(list, idx, delta, lang) },
            onMoveSubcategoryStep = { list, idx, delta -> viewModel.moveSubcategoryStep(list, idx, delta, lang) },
            onReorderCategoryByDrag = { srcId, tgtId, before ->
                viewModel.reorderCategoryByDrag(snapshot, srcId, tgtId, before, lang)
            },
            onReorderSubcategoryByDrag = { srcSub, tgtCatId, tgtSubId, before ->
                viewModel.reorderSubcategoryByDrag(snapshot, srcSub, tgtCatId, tgtSubId, before, lang)
            },
            onBlockedThirdLevel = { viewModel.showBlockedThirdLevelWarning(lang) },
            onOpenCatLimit = { cat -> viewModel.openSheet(ActiveSheet.SetCategoryLimit(cat)) },
            onOpenSubLimit = { cat, sub -> viewModel.openSheet(ActiveSheet.SetSubcategoryLimit(cat, sub)) },
            onDeleteCategory = { cat, moveToCatId -> viewModel.deleteOrArchiveCategory(snapshot, cat.id, moveToCatId) },
            onDeleteSubcategory = { sub -> viewModel.deleteOrArchiveSubcategory(snapshot, sub.id) },
            onNestCategoryInto = { src, tgt, limAction, addPct ->
                viewModel.nestCategoryInto(snapshot, src, tgt, limAction, addPct, lang)
            },
            onReparentSubcategory = { sub, tgt -> viewModel.reparentSubcategory(snapshot, sub, tgt, lang) },
            onPromoteSubcategory = { sub -> viewModel.promoteSubcategoryToMain(snapshot, sub, lang) },
            onRestoreCategory = { cat -> viewModel.restoreCategory(snapshot, cat, lang) },
            onRestoreSubcategory = { sub -> viewModel.restoreSubcategory(snapshot, sub, lang) }
        )
        is ActiveSheet.MonthTransition -> {
            val prevSpent = snapshot.transactions
                .filter { it.month == activeSheet.prevMonth }
                .sumOf { it.amount }
            val prevInc = snapshot.userSettings?.monthlyIncome ?: 0.0
            val unused = (prevInc - prevSpent).coerceAtLeast(0.0)
            MonthTransitionSheet(
                prevMonth = activeSheet.prevMonth,
                newMonth = activeSheet.newMonth,
                prevIncome = snapshot.userSettings?.monthlyIncome,
                unusedBudget = unused,
                prevAutoBudgeting = snapshot.userSettings?.autoBudgeting == true,
                lang = lang,
                isMutating = isMutating,
                onDismiss = { viewModel.closeSheet() },
                onConfirm = { rolloverChoice, newIncome, limitStrategy ->
                    viewModel.completeMonthTransition(
                        snapshot = snapshot,
                        prevMonth = activeSheet.prevMonth,
                        newMonth = activeSheet.newMonth,
                        unusedBudget = unused,
                        rolloverChoice = rolloverChoice,
                        newIncomeInput = newIncome,
                        limitStrategy = limitStrategy,
                        lang = lang,
                        onDone = { viewModel.closeSheet() }
                    )
                }
            )
        }
        is ActiveSheet.ReminderSettings -> ReminderSettingsSheet(
            initialConfig = snapshot.prefs.reminder,
            lang = lang,
            onDismiss = { viewModel.closeSheet() },
            onSave = { config -> viewModel.saveReminderConfig(config, lang) },
            onTestPing = { config -> viewModel.sendTestReminderNotification(config, lang) }
        )
        null -> Unit
    }
}
