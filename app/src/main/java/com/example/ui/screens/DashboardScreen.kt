package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ChartType
import com.example.model.DashboardMetric
import com.example.model.DashboardRange
import com.example.ui.components.CategoryMoMComparisonCard
import com.example.ui.components.CategoryMoMItem
import com.example.ui.components.ConnectedToggleGroup
import com.example.ui.components.ConnectedToggleOption
import com.example.ui.components.DonutChartCard
import com.example.ui.components.DonutSlice
import com.example.ui.components.TrendMonthPoint
import com.example.ui.components.TrendsCanvasChart
import com.example.ui.theme.ChartPalette
import com.example.ui.theme.LocalSemanticColors
import com.example.util.FormatUtils
import com.example.util.Strings
import com.example.viewmodel.BudgetSnapshot
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardScreen(
    snapshot: BudgetSnapshot,
    activeMonth: String,
    lang: String,
    onAddFirstSpending: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var range by remember { mutableStateOf(DashboardRange.LAST_6) }
    var metric by remember { mutableStateOf(DashboardMetric.TOTAL) }
    var chartType by remember { mutableStateOf(ChartType.BAR) }
    var selectedCatId by remember(snapshot.categories) {
        mutableStateOf(snapshot.activeCategories.firstOrNull()?.id ?: "")
    }
    var selectedSubId by remember(snapshot.subcategories) {
        mutableStateOf(snapshot.subcategories.firstOrNull { !it.archived }?.id ?: "")
    }
    var metricDropdownOpen by remember { mutableStateOf(false) }
    var entityDropdownOpen by remember { mutableStateOf(false) }

    if (snapshot.transactions.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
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
                        Strings.get(lang, "dashboard.emptyTitle"),
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                    Text(
                        Strings.get(lang, "dashboard.emptyDesc"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onAddFirstSpending,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.testTag("dashboard_add_first_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(Strings.get(lang, "dashboard.addFirst"))
                    }
                }
            }
        }
        return
    }

    val currentCatsWithSubs = remember(snapshot, activeMonth) {
        snapshot.categoriesWithSpentForMonth(activeMonth, includeArchivedWithSpent = true)
    }
    val prevMonth = remember(activeMonth) { FormatUtils.shiftMonth(activeMonth, -1) }
    val prevCatsWithSubs = remember(snapshot, prevMonth) {
        snapshot.categoriesWithSpentForMonth(prevMonth, includeArchivedWithSpent = true)
    }

    val totalCurrent = remember(currentCatsWithSubs) { currentCatsWithSubs.sumOf { it.spentThisMonth } }
    val currentIncome = if (activeMonth == snapshot.effectiveMonth()) {
        snapshot.userSettings?.monthlyIncome
    } else {
        snapshot.monthlyRecords.firstOrNull { it.month == activeMonth }?.income
    }

    val donutSlices = remember(currentCatsWithSubs, lang) {
        currentCatsWithSubs
            .filter { it.spentThisMonth > 0.0 }
            .sortedByDescending { it.spentThisMonth }
            .mapIndexed { idx, item ->
                DonutSlice(
                    label = item.category.displayName(lang),
                    amount = item.spentThisMonth,
                    color = ChartPalette[idx % ChartPalette.size]
                )
            }
    }

    val momItems = remember(currentCatsWithSubs, prevCatsWithSubs, lang) {
        val prevMap = prevCatsWithSubs.associate { it.category.id to it.spentThisMonth }
        val curMap = currentCatsWithSubs.associate { it.category.id to it.spentThisMonth }
        val allIds = (currentCatsWithSubs.map { it.category } + prevCatsWithSubs.map { it.category })
            .distinctBy { it.id }
        allIds.mapNotNull { cat ->
            val cur = curMap[cat.id] ?: 0.0
            val prev = prevMap[cat.id] ?: 0.0
            if (cur <= 0.0 && prev <= 0.0) null
            else CategoryMoMItem(cat.displayName(lang), cur, prev)
        }.sortedByDescending { maxOf(it.currentSpent, it.previousSpent) }
    }

    val trendMonths = remember(activeMonth, range) {
        val back = if (range == DashboardRange.TWO_MONTHS) 1 else (range.monthsBack - 1)
        (back downTo 0).map { offset -> FormatUtils.shiftMonth(activeMonth, -offset) }
    }

    val trendPoints = remember(trendMonths, snapshot, metric, selectedCatId, selectedSubId) {
        val recordsMap = snapshot.monthlyRecords.associateBy { it.month }
        trendMonths.map { mKey ->
            val txs = snapshot.transactions.filter { it.month == mKey }
            val label = FormatUtils.formatShortMonthLabel(mKey)
            when (metric) {
                DashboardMetric.TOTAL -> TrendMonthPoint(
                    monthLabel = label,
                    primaryValue = txs.sumOf { it.amount }
                )
                DashboardMetric.INCOME_VS_SPEND -> {
                    val inc = if (mKey == snapshot.effectiveMonth()) {
                        snapshot.userSettings?.monthlyIncome ?: 0.0
                    } else {
                        recordsMap[mKey]?.income ?: 0.0
                    }
                    TrendMonthPoint(
                        monthLabel = label,
                        primaryValue = txs.sumOf { it.amount },
                        secondaryValue = inc
                    )
                }
                DashboardMetric.CATEGORY -> TrendMonthPoint(
                    monthLabel = label,
                    primaryValue = txs.filter { it.categoryId == selectedCatId }.sumOf { it.amount }
                )
                DashboardMetric.SUBCATEGORY -> TrendMonthPoint(
                    monthLabel = label,
                    primaryValue = txs.filter { it.subcategoryId == selectedSubId }.sumOf { it.amount }
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) {
        MediumFlexibleTopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            title = {
                Text(
                    text = Strings.get(lang, "nav.dashboard"),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            },
            subtitle = {
                Text(
                    text = FormatUtils.formatMonthLabel(activeMonth, lang),
                    style = MaterialTheme.typography.labelLarge
                )
            },
            scrollBehavior = scrollBehavior
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "dash_hero") {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(semantic.heroGradient))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${Strings.get(lang, "dashboard.totalSpending")} · ${FormatUtils.formatMonthLabel(activeMonth, lang)}",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FormatUtils.formatCurrency(totalCurrent),
                            style = MaterialTheme.typography.displaySmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (currentIncome != null && currentIncome > 0.0) {
                            val rem = currentIncome - totalCurrent
                            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                Column {
                                    Text(Strings.get(lang, "dashboard.income"), style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        FormatUtils.formatCurrency(currentIncome),
                                        style = MaterialTheme.typography.titleSmallEmphasized
                                    )
                                }
                                Column {
                                    Text(
                                        if (rem >= 0) Strings.get(lang, "dashboard.remaining") else Strings.get(lang, "main.exceeded"),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Text(
                                        FormatUtils.formatCurrency(abs(rem)),
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        color = if (rem >= 0) semantic.success else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "donut_card") {
                DonutChartCard(
                    title = Strings.get(lang, "dashboard.spendingByCategory"),
                    totalAmount = totalCurrent,
                    slices = donutSlices,
                    lang = lang
                )
            }

            item(key = "mom_card") {
                CategoryMoMComparisonCard(
                    items = momItems,
                    lang = lang
                )
            }

            item(key = "trends_card") {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = Strings.get(lang, "dashboard.comparison"),
                            style = MaterialTheme.typography.titleMediumEmphasized
                        )

                        ConnectedToggleGroup(
                            options = listOf(
                                ConnectedToggleOption(
                                    value = ChartType.BAR,
                                    label = Strings.get(lang, "dashboard.barChart"),
                                    icon = Icons.Rounded.BarChart
                                ),
                                ConnectedToggleOption(
                                    value = ChartType.LINE,
                                    label = Strings.get(lang, "dashboard.lineChart"),
                                    icon = Icons.Rounded.ShowChart
                                )
                            ),
                            selected = chartType,
                            onSelected = { chartType = it },
                            equalWidth = true
                        )

                        ConnectedToggleGroup(
                            options = listOf(
                                ConnectedToggleOption(DashboardRange.TWO_MONTHS, Strings.get(lang, "dashboard.prevMonth")),
                                ConnectedToggleOption(DashboardRange.LAST_3, Strings.get(lang, "dashboard.last3")),
                                ConnectedToggleOption(DashboardRange.LAST_6, Strings.get(lang, "dashboard.last6")),
                                ConnectedToggleOption(DashboardRange.LAST_12, Strings.get(lang, "dashboard.last12"))
                            ),
                            selected = range,
                            onSelected = { range = it },
                            equalWidth = false
                        )

                        val metricLabel = when (metric) {
                            DashboardMetric.TOTAL -> Strings.get(lang, "dashboard.metricTotal")
                            DashboardMetric.INCOME_VS_SPEND -> Strings.get(lang, "dashboard.metricIncomeVsSpend")
                            DashboardMetric.CATEGORY -> Strings.get(lang, "dashboard.metricCategory")
                            DashboardMetric.SUBCATEGORY -> Strings.get(lang, "dashboard.metricSubcategory")
                        }
                        ExposedDropdownMenuBox(
                            expanded = metricDropdownOpen,
                            onExpandedChange = { metricDropdownOpen = !metricDropdownOpen }
                        ) {
                            OutlinedTextField(
                                value = metricLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(Strings.get(lang, "dashboard.metricLabel")) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(metricDropdownOpen) },
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(
                                expanded = metricDropdownOpen,
                                onDismissRequest = { metricDropdownOpen = false }
                            ) {
                                listOf(
                                    DashboardMetric.TOTAL to Strings.get(lang, "dashboard.metricTotal"),
                                    DashboardMetric.INCOME_VS_SPEND to Strings.get(lang, "dashboard.metricIncomeVsSpend"),
                                    DashboardMetric.CATEGORY to Strings.get(lang, "dashboard.metricCategory"),
                                    DashboardMetric.SUBCATEGORY to Strings.get(lang, "dashboard.metricSubcategory")
                                ).forEach { (m, l) ->
                                    DropdownMenuItem(
                                        text = { Text(l) },
                                        onClick = {
                                            metric = m
                                            metricDropdownOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        if (metric == DashboardMetric.CATEGORY || metric == DashboardMetric.SUBCATEGORY) {
                            val catMap = snapshot.categories.associateBy { it.id }
                            val selectedLabel = if (metric == DashboardMetric.CATEGORY) {
                                snapshot.categories.firstOrNull { it.id == selectedCatId }?.displayName(lang) ?: ""
                            } else {
                                val sub = snapshot.subcategories.firstOrNull { it.id == selectedSubId }
                                if (sub != null) "${catMap[sub.categoryId]?.displayName(lang) ?: ""} · ${sub.displayName(lang)}" else ""
                            }

                            ExposedDropdownMenuBox(
                                expanded = entityDropdownOpen,
                                onExpandedChange = { entityDropdownOpen = !entityDropdownOpen }
                            ) {
                                OutlinedTextField(
                                    value = selectedLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = {
                                        Text(
                                            if (metric == DashboardMetric.CATEGORY) Strings.get(lang, "modal.category")
                                            else Strings.get(lang, "modal.subcategory")
                                        )
                                    },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(entityDropdownOpen) },
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                )
                                ExposedDropdownMenu(
                                    expanded = entityDropdownOpen,
                                    onDismissRequest = { entityDropdownOpen = false }
                                ) {
                                    if (metric == DashboardMetric.CATEGORY) {
                                        snapshot.categories.forEach { cat ->
                                            DropdownMenuItem(
                                                text = { Text(cat.displayName(lang)) },
                                                onClick = {
                                                    selectedCatId = cat.id
                                                    entityDropdownOpen = false
                                                }
                                            )
                                        }
                                    } else {
                                        snapshot.subcategories.forEach { sub ->
                                            val parent = catMap[sub.categoryId]?.displayName(lang) ?: ""
                                            DropdownMenuItem(
                                                text = { Text("$parent · ${sub.displayName(lang)}") },
                                                onClick = {
                                                    selectedSubId = sub.id
                                                    entityDropdownOpen = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val primaryLegend = when (metric) {
                            DashboardMetric.TOTAL -> Strings.get(lang, "dashboard.totalSpending")
                            DashboardMetric.INCOME_VS_SPEND -> Strings.get(lang, "dashboard.totalSpending")
                            DashboardMetric.CATEGORY -> snapshot.categories.firstOrNull { it.id == selectedCatId }?.displayName(lang)
                                ?: Strings.get(lang, "modal.category")
                            DashboardMetric.SUBCATEGORY -> snapshot.subcategories.firstOrNull { it.id == selectedSubId }?.displayName(lang)
                                ?: Strings.get(lang, "modal.subcategory")
                        }
                        val secondaryLegend = if (metric == DashboardMetric.INCOME_VS_SPEND) {
                            Strings.get(lang, "dashboard.income")
                        } else null

                        TrendsCanvasChart(
                            points = trendPoints,
                            chartType = chartType,
                            primaryLabel = primaryLegend,
                            secondaryLabel = secondaryLegend,
                            lang = lang
                        )
                    }
                }
            }
        }
    }
}
