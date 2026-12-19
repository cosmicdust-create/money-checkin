package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.TransactionDoc
import com.example.ui.theme.LocalSemanticColors
import com.example.util.FormatUtils
import com.example.util.Strings
import com.example.viewmodel.BudgetSnapshot
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryScreen(
    snapshot: BudgetSnapshot,
    lang: String,
    onEditTx: (TransactionDoc) -> Unit,
    onDeleteTx: (TransactionDoc) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val catMap = remember(snapshot.categories) { snapshot.categories.associateBy { it.id } }
    val subMap = remember(snapshot.subcategories) { snapshot.subcategories.associateBy { it.id } }
    val recordsMap = remember(snapshot.monthlyRecords) { snapshot.monthlyRecords.associateBy { it.month } }

    val groupedByMonth = remember(snapshot.transactions, snapshot.monthlyRecords, snapshot.userSettings) {
        val txsByMonth = snapshot.transactions.groupBy { it.month }
        val allMonths = (txsByMonth.keys + recordsMap.keys).distinct().sortedDescending()
        allMonths.map { monthKey ->
            monthKey to (txsByMonth[monthKey] ?: emptyList())
        }
    }

    val expandedMonths = remember {
        mutableStateMapOf<String, Boolean>().apply {
            val current = snapshot.effectiveMonth()
            put(current, true)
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
                    text = Strings.get(lang, "nav.history"),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            },
            subtitle = {
                Text(
                    text = "${snapshot.transactions.size} ${Strings.get(lang, "history.transactions")}",
                    style = MaterialTheme.typography.labelLarge
                )
            },
            scrollBehavior = scrollBehavior
        )

        if (groupedByMonth.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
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
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(28.dp)
                            )
                        }
                        Text(
                            text = Strings.get(lang, "history.noData"),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(groupedByMonth, key = { it.first }) { (monthKey, txs) ->
                val isExpanded = expandedMonths[monthKey] ?: (monthKey == snapshot.effectiveMonth())
                val totalSpent = txs.sumOf { it.amount }
                val record = recordsMap[monthKey]
                val monthIncome = if (monthKey == snapshot.effectiveMonth()) {
                    snapshot.userSettings?.monthlyIncome
                } else {
                    record?.income
                }
                val chevronRotation by animateFloatAsState(
                    targetValue = if (isExpanded) 180f else 0f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "history_chevron"
                )

                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { expandedMonths[monthKey] = !isExpanded }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = FormatUtils.formatMonthLabel(monthKey, lang),
                                    style = MaterialTheme.typography.titleMediumEmphasized
                                )
                                Text(
                                    text = "${txs.size} ${Strings.get(lang, "history.transactions")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = FormatUtils.formatCurrency(totalSpent),
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
                            )
                        }

                        if (monthIncome != null && monthIncome > 0.0) {
                            Spacer(Modifier.height(8.dp))
                            val remaining = monthIncome - totalSpent
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "${Strings.get(lang, "history.income")}: ${FormatUtils.formatCurrency(monthIncome)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${if (remaining >= 0) Strings.get(lang, "history.remaining") else Strings.get(lang, "main.exceeded")}: ${FormatUtils.formatCurrency(abs(remaining))}",
                                    style = MaterialTheme.typography.labelMediumEmphasized,
                                    color = if (remaining >= 0) semantic.success else MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        if (record?.rolloverChoice != null && record.rolloverAmount > 0.0) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "${Strings.get(lang, "history.rollover")}: ${FormatUtils.formatCurrency(record.rolloverAmount)}",
                                    style = MaterialTheme.typography.labelSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = isExpanded && txs.isNotEmpty(),
                            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
                        ) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Spacer(Modifier.height(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    txs.forEach { tx ->
                                        val dismissState = rememberSwipeToDismissBoxState(
                                            confirmValueChange = { value ->
                                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                                    onDeleteTx(tx)
                                                    true
                                                } else {
                                                    false
                                                }
                                            }
                                        )
                                        val catName = catMap[tx.categoryId]?.displayName(lang) ?: ""
                                        val subName = subMap[tx.subcategoryId]?.displayName(lang) ?: ""
                                        val title = tx.name.ifBlank { subName.ifBlank { catName } }

                                        SwipeToDismissBox(
                                            state = dismissState,
                                            enableDismissFromStartToEnd = false,
                                            backgroundContent = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(MaterialTheme.shapes.large)
                                                        .background(MaterialTheme.colorScheme.errorContainer)
                                                        .padding(horizontal = 16.dp),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        contentDescription = Strings.get(lang, "modal.delete"),
                                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                        ) {
                                            Surface(
                                                onClick = { onEditTx(tx) },
                                                shape = MaterialTheme.shapes.large,
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = title,
                                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "$catName · $subName • ${tx.date} ${tx.time}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = "-${FormatUtils.formatCurrency(tx.amount)}",
                                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                    IconButton(
                                                        onClick = { onDeleteTx(tx) },
                                                        shapes = IconButtonDefaults.shapes()
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Delete,
                                                            contentDescription = Strings.get(lang, "modal.delete"),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

