package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.model.CategoryDoc
import com.example.model.CategoryWithSubs
import com.example.model.EntryMethod
import com.example.model.SubcategoryDoc
import com.example.ui.components.CategoryDragState
import com.example.ui.components.DragDropOutcome
import com.example.ui.components.DragGhostOverlay
import com.example.ui.components.DragSource
import com.example.ui.components.DropTargetKind
import com.example.ui.components.NestConfirmationDialog
import com.example.ui.components.PromoteDropZoneBanner
import com.example.ui.components.rememberCategoryDragState
import com.example.ui.theme.LocalSemanticColors
import com.example.util.FormatUtils
import com.example.util.Strings
import com.example.viewmodel.BudgetSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    snapshot: BudgetSnapshot,
    activeMonth: String,
    lang: String,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onBackToCurrent: () -> Unit,
    onOpenIncome: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAutoBudget: () -> Unit,
    onAutoBalanceLargest: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    onOpenReminderSettings: () -> Unit,
    onAddSpending: (catId: String?, subId: String?) -> Unit,
    onOpenCatLimit: (CategoryDoc) -> Unit,
    onOpenSubLimit: (CategoryDoc, SubcategoryDoc) -> Unit,
    onReorderCategoryByDrag: (sourceCatId: String, targetCatId: String, insertBefore: Boolean) -> Unit,
    onNestCategoryInto: (sourceCat: CategoryDoc, targetCat: CategoryDoc, limitAction: String, addPct: Boolean) -> Unit,
    onReorderSubcategoryByDrag: (sourceSub: SubcategoryDoc, targetCatId: String, targetSubId: String, insertBefore: Boolean) -> Unit,
    onReparentSubcategory: (sourceSub: SubcategoryDoc, targetCat: CategoryDoc) -> Unit,
    onPromoteSubcategory: (sourceSub: SubcategoryDoc) -> Unit,
    onBlockedThirdLevel: () -> Unit,
    onRefreshFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val currentMonth = snapshot.effectiveMonth()
    val isViewingPast = activeMonth != currentMonth
    val catsWithSubs = remember(snapshot, activeMonth, isViewingPast) {
        snapshot.categoriesWithSpentForMonth(activeMonth, includeArchivedWithSpent = isViewingPast)
    }

    val totalSpent = remember(catsWithSubs) { catsWithSubs.sumOf { it.spentThisMonth } }
    val monthIncome = if (isViewingPast) {
        snapshot.monthlyRecords.firstOrNull { it.month == activeMonth }?.income
    } else {
        snapshot.userSettings?.monthlyIncome
    }

    val autoBudgeting = snapshot.userSettings?.autoBudgeting == true
    val activePctSum = remember(snapshot.categories) { snapshot.activeCategories.sumOf { it.percentage } }
    val showPctWarning = autoBudgeting && !isViewingPast && snapshot.activeCategories.isNotEmpty() && abs(activePctSum - 100.0) > 0.01
    val showOverspendIncome = !isViewingPast && monthIncome != null && monthIncome > 0.0 && totalSpent > monthIncome

    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }
    var isRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val listState = rememberLazyListState()
    val dragState = rememberCategoryDragState(lang)
    var pendingNestPair by remember { mutableStateOf<Pair<CategoryDoc, CategoryDoc>?>(null) }

    // Auto-scroll LazyColumn when dragging near top or bottom edges
    LaunchedEffect(dragState.activeSource, dragState.pointerRoot) {
        while (dragState.activeSource != null) {
            val y = dragState.pointerRoot?.y
            val top = dragState.containerTopInRoot
            val bottom = dragState.containerBottomInRoot
            if (y != null && bottom > top) {
                val threshold = 130f
                when {
                    y < top + threshold -> listState.scrollBy(-18f)
                    y > bottom - threshold -> listState.scrollBy(18f)
                }
            }
            delay(16)
        }
    }

    fun handleDropOutcome(outcome: DragDropOutcome?) {
        when (outcome) {
            is DragDropOutcome.ReorderCategory ->
                onReorderCategoryByDrag(outcome.sourceCatId, outcome.targetCatId, outcome.insertBefore)
            is DragDropOutcome.NestCategory ->
                pendingNestPair = outcome.sourceCat to outcome.targetCat
            is DragDropOutcome.ReorderSubcategory ->
                onReorderSubcategoryByDrag(
                    outcome.sourceSub,
                    outcome.targetCatId,
                    outcome.targetSubId,
                    outcome.insertBefore
                )
            is DragDropOutcome.ReparentSubcategory ->
                onReparentSubcategory(outcome.sourceSub, outcome.targetCat)
            is DragDropOutcome.PromoteSubcategory ->
                onPromoteSubcategory(outcome.sourceSub)
            is DragDropOutcome.BlockedThirdLevel ->
                onBlockedThirdLevel()
            null -> Unit
        }
    }

    val pullRefreshState = rememberPullToRefreshState()

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevMonth,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.testTag("home_prev_month_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = Strings.get(lang, "main.prevMonth")
                        )
                    }
                    Text(
                        text = FormatUtils.formatMonthLabel(activeMonth, lang),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = onNextMonth,
                        enabled = activeMonth < currentMonth,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.testTag("home_next_month_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = Strings.get(lang, "main.nextMonth")
                        )
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = onOpenReminderSettings,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.testTag("home_reminder_bell_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = Strings.get(lang, "reminder.title"),
                        tint = if (snapshot.prefs.reminder.enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenCategoryManager,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.testTag("home_manage_categories_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = Strings.get(lang, "context.manage")
                    )
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val b = coords.boundsInRoot()
                        dragState.containerOriginInRoot = coords.positionInRoot()
                        dragState.containerTopInRoot = b.top
                        dragState.containerBottomInRoot = b.bottom
                    }
                }
        ) {
            PullToRefreshBox(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                onRefresh = {
                    scope.launch {
                        isRefreshing = true
                        delay(450)
                        isRefreshing = false
                        onRefreshFeedback()
                    }
                },
                indicator = {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullRefreshState,
                        isRefreshing = isRefreshing,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = dragState.activeSource == null,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isViewingPast) {
                        item(key = "past_month_banner") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${Strings.get(lang, "main.viewingMonth")}: ${FormatUtils.formatMonthLabel(activeMonth, lang)}",
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onBackToCurrent,
                                        shapes = ButtonDefaults.shapes()
                                    ) {
                                        Text(Strings.get(lang, "main.backToCurrent"))
                                    }
                                }
                            }
                        }
                    }

                    item(key = "hero_card") {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {},
                                    onDoubleClick = onOpenDashboard
                                )
                                .testTag("home_hero_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Brush.linearGradient(semantic.heroGradient))
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = Strings.get(lang, "main.totalSpent"),
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    IconButton(
                                        onClick = onOpenDashboard,
                                        shapes = IconButtonDefaults.shapes(),
                                        modifier = Modifier.testTag("home_hero_dashboard_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.PieChart,
                                            contentDescription = Strings.get(lang, "nav.dashboard"),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Text(
                                    text = FormatUtils.formatCurrency(totalSpent),
                                    style = MaterialTheme.typography.displaySmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (monthIncome != null && monthIncome > 0.0) {
                                        val remaining = monthIncome - totalSpent
                                        Column {
                                            Text(
                                                text = if (remaining >= 0) Strings.get(lang, "main.remaining")
                                                else Strings.get(lang, "main.overLimit"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = FormatUtils.formatCurrency(abs(remaining)),
                                                style = MaterialTheme.typography.titleMediumEmphasized,
                                                color = if (remaining >= 0) semantic.success else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.width(1.dp))
                                    }

                                    if (!isViewingPast) {
                                        FilledTonalButton(
                                            onClick = onOpenIncome,
                                            shapes = ButtonDefaults.shapes(),
                                            modifier = Modifier.testTag("home_income_btn")
                                        ) {
                                            Icon(
                                                Icons.Rounded.AccountBalanceWallet,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (monthIncome != null && monthIncome > 0.0) {
                                                    "${Strings.get(lang, "main.editIncomePrompt")} (${FormatUtils.formatCurrency(monthIncome)})"
                                                } else {
                                                    Strings.get(lang, "main.setIncomePrompt")
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                if (showPctWarning) {
                    item(key = "pct_warning") {
                        Surface(
                            shape = MaterialTheme.shapes.largeIncreased,
                            color = semantic.warningContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = semantic.onWarningContainer
                                    )
                                    Text(
                                        text = Strings.get(lang, "main.percentWarnTitle")
                                            .replace("{pct}", activePctSum.toInt().toString()),
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        color = semantic.onWarningContainer
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onOpenAutoBudget,
                                        shapes = ButtonDefaults.shapes()
                                    ) {
                                        Text(Strings.get(lang, "main.percentWarnBtn"))
                                    }
                                    Button(
                                        onClick = onAutoBalanceLargest,
                                        shapes = ButtonDefaults.shapes()
                                    ) {
                                        Text(Strings.get(lang, "main.percentAutoFix"))
                                    }
                                }
                            }
                        }
                    }
                }

                if (showOverspendIncome) {
                    item(key = "overspend_warning") {
                        Surface(
                            shape = MaterialTheme.shapes.largeIncreased,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = "${Strings.get(lang, "overspend.incomeWarning")} (${Strings.get(lang, "overspend.exceeded")} ${FormatUtils.formatCurrency(totalSpent - (monthIncome ?: 0.0))})",
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onOpenIncome,
                                        shapes = ButtonDefaults.shapes()
                                    ) {
                                        Text(Strings.get(lang, "overspend.addIncome"))
                                    }
                                    Button(
                                        onClick = onOpenHistory,
                                        shapes = ButtonDefaults.shapes(),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text(Strings.get(lang, "overspend.reviewSpending"))
                                    }
                                }
                            }
                        }
                    }
                }

                if (catsWithSubs.isEmpty()) {
                    item(key = "empty_categories") {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = Strings.get(lang, "main.noCategories"),
                                    style = MaterialTheme.typography.titleMediumEmphasized
                                )
                                Text(
                                    text = Strings.get(lang, "main.noCategoriesHint"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onOpenCategoryManager,
                                    shapes = ButtonDefaults.shapes(),
                                    modifier = Modifier.testTag("home_add_first_category_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(Strings.get(lang, "main.addFirstCategory"))
                                }
                            }
                        }
                    }
                } else {
                    items(catsWithSubs, key = { it.category.id }) { item ->
                        val expanded = expandedMap[item.category.id] ?: true
                        CategoryCard(
                            item = item,
                            expanded = expanded,
                            entryMethod = snapshot.prefs.entryMethod,
                            isViewingPast = isViewingPast,
                            lang = lang,
                            dragState = dragState,
                            allCategories = snapshot.categories,
                            onDropFinished = ::handleDropOutcome,
                            onToggleExpand = { expandedMap[item.category.id] = !expanded },
                            onPlusClick = { subId -> onAddSpending(item.category.id, subId) },
                            onOpenCatLimit = { onOpenCatLimit(item.category) },
                            onOpenSubLimit = { sub -> onOpenSubLimit(item.category, sub) }
                        )
                    }

                    if (!isViewingPast) {
                        item(key = "bottom_manage_row") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = Strings.get(lang, "drag.hintHome"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                OutlinedButton(
                                    onClick = onOpenCategoryManager,
                                    shapes = ButtonDefaults.shapes(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(ButtonDefaults.MediumContainerHeight)
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(Strings.get(lang, "context.manage"))
                                }
                            }
                        }
                    }
                }
            }
        }

            // Promote drop zone pinned at top while dragging a sub-category
            PromoteDropZoneBanner(
                dragState = dragState,
                lang = lang,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            // Floating drag ghost pill
            DragGhostOverlay(dragState = dragState, lang = lang)
        }
    }

    pendingNestPair?.let { (srcCat, tgtCat) ->
        NestConfirmationDialog(
            sourceCat = srcCat,
            targetCat = tgtCat,
            autoBudgeting = autoBudgeting,
            lang = lang,
            onDismiss = { pendingNestPair = null },
            onConfirm = { limitAction, addPct ->
                onNestCategoryInto(srcCat, tgtCat, limitAction, addPct)
                pendingNestPair = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CategoryCard(
    item: CategoryWithSubs,
    expanded: Boolean,
    entryMethod: EntryMethod,
    isViewingPast: Boolean,
    lang: String,
    dragState: CategoryDragState,
    allCategories: List<CategoryDoc>,
    onDropFinished: (DragDropOutcome?) -> Unit,
    onToggleExpand: () -> Unit,
    onPlusClick: (subId: String?) -> Unit,
    onOpenCatLimit: () -> Unit,
    onOpenSubLimit: (SubcategoryDoc) -> Unit
) {
    val cat = item.category
    val limit = cat.limitAmount
    val spent = item.spentThisMonth
    val overLimit = limit != null && limit > 0.0 && spent > limit
    val semantic = LocalSemanticColors.current
    val haptic = LocalHapticFeedback.current

    val canDrag = !isViewingPast && !cat.archived
    val isDraggingSelf = (dragState.activeSource as? DragSource.Cat)?.cat?.id == cat.id
    val dropMatch = dragState.currentDrop
    val isDropBefore = dropMatch?.kind == DropTargetKind.CAT_BEFORE && dropMatch.targetCatId == cat.id
    val isDropAfter = dropMatch?.kind == DropTargetKind.CAT_AFTER && dropMatch.targetCatId == cat.id
    val isDropCenter = (dropMatch?.kind == DropTargetKind.CAT_NEST || dropMatch?.kind == DropTargetKind.SUB_MOVE_TO_CAT) &&
        dropMatch.targetCatId == cat.id

    var headerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "cat_chevron_${cat.id}"
    )

    DisposableEffect(cat.id, canDrag) {
        onDispose { dragState.unregisterCatBounds(cat.id) }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = if (isDropCenter) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.surfaceContainerLowest,
            border = if (isDropCenter) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isDraggingSelf) 0.45f else 1f)
                .onGloballyPositioned { coords ->
                    if (canDrag) dragState.registerCatBounds(cat.id, coords)
                }
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            headerCoords = coords
                        }
                        .then(
                            if (canDrag) {
                                Modifier.pointerInput(cat.id, canDrag) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { localOffset ->
                                            val coords = headerCoords ?: return@detectDragGesturesAfterLongPress
                                            if (coords.isAttached) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                dragState.startDrag(
                                                    DragSource.Cat(cat),
                                                    coords.localToRoot(localOffset)
                                                )
                                            }
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val coords = headerCoords ?: return@detectDragGesturesAfterLongPress
                                            if (coords.isAttached) {
                                                dragState.updateDrag(coords.localToRoot(change.position))
                                            }
                                        },
                                        onDragEnd = {
                                            onDropFinished(dragState.finishDrag(allCategories))
                                        },
                                        onDragCancel = {
                                            dragState.cancel()
                                        }
                                    )
                                }
                            } else Modifier
                        )
                        .clickable(onClick = onToggleExpand),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canDrag) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier
                                .size(20.dp)
                                .padding(end = 4.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = cat.displayName(lang),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (limit != null && limit > 0.0) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (cat.limitAuto) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = if (cat.limitAuto) "${Strings.get(lang, "main.autoLimit")} ${cat.percentage.toInt()}%"
                                        else Strings.get(lang, "main.manualLimit"),
                                        style = MaterialTheme.typography.labelSmallEmphasized,
                                        color = if (cat.limitAuto) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = FormatUtils.formatCurrency(spent),
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            if (limit != null && limit > 0.0) {
                                Text(
                                    text = "/ ${FormatUtils.formatCurrency(limit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!isViewingPast && entryMethod == EntryMethod.PLUS) {
                        IconButton(
                            onClick = { onPlusClick(item.subcategories.firstOrNull()?.id) },
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = Strings.get(lang, "fab.spend"),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    if (!isViewingPast) {
                        IconButton(
                            onClick = onOpenCatLimit,
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = Strings.get(lang, "context.setLimit"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleExpand,
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(
                            Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.rotate(chevronRotation)
                        )
                    }
                }

                if (limit != null && limit > 0.0) {
                    Spacer(Modifier.height(10.dp))
                    val animatedProgress by animateFloatAsState(
                        targetValue = (spent / limit).toFloat().coerceIn(0f, 1f),
                        animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                        label = "cat_progress_${cat.id}"
                    )
                    LinearWavyProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    if (overLimit) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${Strings.get(lang, "main.exceeded")} ${FormatUtils.formatCurrency(spent - limit)}",
                            style = MaterialTheme.typography.labelSmallEmphasized,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                AnimatedVisibility(visible = expanded && item.subcategories.isNotEmpty()) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item.subcategories.forEach { sub ->
                                val subSpent = item.spentBySubId[sub.id] ?: 0.0
                                val subLimit = sub.limitAmount
                                val subOver = subLimit != null && subLimit > 0.0 && subSpent > subLimit
                                val canDragSub = !isViewingPast && !sub.archived && !cat.archived
                                val isDraggingSub = (dragState.activeSource as? DragSource.Sub)?.sub?.id == sub.id
                                val subDropBefore = dropMatch?.kind == DropTargetKind.SUB_BEFORE && dropMatch.targetSubId == sub.id
                                val subDropAfter = dropMatch?.kind == DropTargetKind.SUB_AFTER && dropMatch.targetSubId == sub.id
                                val subDropBlocked = dropMatch?.kind == DropTargetKind.SUB_SUB_BLOCKED && dropMatch.targetSubId == sub.id
                                var subCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                                DisposableEffect(sub.id, canDragSub) {
                                    onDispose { dragState.unregisterSubBounds(sub.id) }
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = if (subDropBlocked) MaterialTheme.colorScheme.errorContainer
                                        else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = if (subDropBlocked) BorderStroke(1.5.dp, MaterialTheme.colorScheme.error) else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (isDraggingSub) 0.45f else 1f)
                                            .onGloballyPositioned { coords ->
                                                subCoords = coords
                                                if (canDragSub) dragState.registerSubBounds(cat.id, sub.id, coords)
                                            }
                                            .then(
                                                if (canDragSub) {
                                                    Modifier.pointerInput(sub.id, canDragSub) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = { localOffset ->
                                                                val coords = subCoords ?: return@detectDragGesturesAfterLongPress
                                                                if (coords.isAttached) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    dragState.startDrag(
                                                                        DragSource.Sub(cat, sub),
                                                                        coords.localToRoot(localOffset)
                                                                    )
                                                                }
                                                            },
                                                            onDrag = { change, _ ->
                                                                change.consume()
                                                                val coords = subCoords ?: return@detectDragGesturesAfterLongPress
                                                                if (coords.isAttached) {
                                                                    dragState.updateDrag(coords.localToRoot(change.position))
                                                                }
                                                            },
                                                            onDragEnd = {
                                                                onDropFinished(dragState.finishDrag(allCategories))
                                                            },
                                                            onDragCancel = {
                                                                dragState.cancel()
                                                            }
                                                        )
                                                    }
                                                } else Modifier
                                            )
                                            .clickable(enabled = !isViewingPast) {
                                                onPlusClick(sub.id)
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = sub.displayName(lang),
                                                    style = MaterialTheme.typography.bodyMediumEmphasized,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = if (subLimit != null && subLimit > 0.0) {
                                                        "${FormatUtils.formatCurrency(subSpent)} / ${FormatUtils.formatCurrency(subLimit)}"
                                                    } else {
                                                        FormatUtils.formatCurrency(subSpent)
                                                    },
                                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                                    color = if (subOver) MaterialTheme.colorScheme.error
                                                    else if (subSpent > 0.0) semantic.success
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (!isViewingPast) {
                                                    IconButton(
                                                        onClick = { onOpenSubLimit(sub) },
                                                        shapes = IconButtonDefaults.shapes()
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Edit,
                                                            contentDescription = Strings.get(lang, "context.setLimit"),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                                if (!isViewingPast && entryMethod == EntryMethod.PLUS) {
                                                    IconButton(
                                                        onClick = { onPlusClick(sub.id) },
                                                        shapes = IconButtonDefaults.shapes()
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Add,
                                                            contentDescription = Strings.get(lang, "fab.spend"),
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                            if (subLimit != null && subLimit > 0.0) {
                                                Spacer(Modifier.height(6.dp))
                                                LinearProgressIndicator(
                                                    progress = { (subSpent / subLimit).toFloat().coerceIn(0f, 1f) },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp),
                                                    color = if (subOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                                )
                                            }
                                        }
                                    }

                                    if (subDropBefore) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth()
                                                .offset(y = (-5).dp)
                                                .height(3.dp)
                                                .zIndex(2f)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                    if (subDropAfter) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .offset(y = 5.dp)
                                                .height(3.dp)
                                                .zIndex(2f)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isDropBefore) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .offset(y = (-6).dp)
                    .height(4.dp)
                    .zIndex(2f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        if (isDropAfter) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .offset(y = 6.dp)
                    .height(4.dp)
                    .zIndex(2f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}
