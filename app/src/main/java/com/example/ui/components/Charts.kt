package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ChartType
import com.example.ui.theme.ChartPalette
import com.example.ui.theme.LocalSemanticColors
import com.example.util.FormatUtils
import com.example.util.Strings
import kotlin.math.max
import kotlin.math.roundToInt

data class DonutSlice(
    val label: String,
    val amount: Double,
    val color: Color
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DonutChartCard(
    title: String,
    totalAmount: Double,
    slices: List<DonutSlice>,
    lang: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(14.dp))
            if (slices.isEmpty() || totalAmount <= 0.0) {
                Text(
                    text = Strings.get(lang, "dashboard.noData"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    Canvas(modifier = Modifier.size(168.dp)) {
                        val strokeWidth = 28.dp.toPx()
                        val diameter = size.minDimension - strokeWidth
                        val topLeft = Offset(
                            (size.width - diameter) / 2f,
                            (size.height - diameter) / 2f
                        )
                        val arcSize = Size(diameter, diameter)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth)
                        )
                        var startAngle = -90f
                        slices.forEach { slice ->
                            val sweep = ((slice.amount / totalAmount) * 360.0).toFloat()
                            if (sweep > 0.4f) {
                                drawArc(
                                    color = slice.color,
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - 1.5f).coerceAtLeast(0.5f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                            }
                            startAngle += sweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = Strings.get(lang, "dashboard.totalSpending"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FormatUtils.formatCurrency(totalAmount),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slices.forEach { slice ->
                        val pct = ((slice.amount / totalAmount) * 100.0).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(slice.color)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = slice.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${FormatUtils.formatCurrency(slice.amount)} ($pct%)",
                                style = MaterialTheme.typography.labelMediumEmphasized,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

data class CategoryMoMItem(
    val name: String,
    val currentSpent: Double,
    val previousSpent: Double
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CategoryMoMComparisonCard(
    items: List<CategoryMoMItem>,
    lang: String,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val maxVal = max(
        1.0,
        items.maxOfOrNull { max(it.currentSpent, it.previousSpent) } ?: 1.0
    )

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = Strings.get(lang, "dashboard.catMoMTitle"),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendDot(
                    color = MaterialTheme.colorScheme.primary,
                    label = Strings.get(lang, "dashboard.thisMonth")
                )
                LegendDot(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    label = Strings.get(lang, "dashboard.lastMonthLabel")
                )
            }
            Spacer(Modifier.height(14.dp))
            if (items.isEmpty()) {
                Text(
                    text = Strings.get(lang, "dashboard.noData"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items.forEach { item ->
                        val deltaText: String?
                        val deltaBg: Color
                        val deltaFg: Color
                        when {
                            item.previousSpent <= 0.0 && item.currentSpent > 0.0 -> {
                                deltaText = Strings.get(lang, "dashboard.newSpend")
                                deltaBg = MaterialTheme.colorScheme.primaryContainer
                                deltaFg = MaterialTheme.colorScheme.onPrimaryContainer
                            }
                            item.previousSpent > 0.0 -> {
                                val pct = (((item.currentSpent - item.previousSpent) / item.previousSpent) * 100.0).roundToInt()
                                deltaText = if (pct > 0) "+$pct%" else "$pct%"
                                if (pct > 0) {
                                    deltaBg = MaterialTheme.colorScheme.errorContainer
                                    deltaFg = MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    deltaBg = semantic.successContainer
                                    deltaFg = semantic.onSuccessContainer
                                }
                            }
                            else -> {
                                deltaText = null
                                deltaBg = Color.Transparent
                                deltaFg = Color.Transparent
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (deltaText != null) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = deltaBg
                                    ) {
                                        Text(
                                            text = deltaText,
                                            style = MaterialTheme.typography.labelSmallEmphasized,
                                            color = deltaFg,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            val currentProgress by animateFloatAsState(
                                targetValue = (item.currentSpent / maxVal).toFloat().coerceIn(0f, 1f),
                                animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                                label = "mom_cur_${item.name}"
                            )
                            val previousProgress by animateFloatAsState(
                                targetValue = (item.previousSpent / maxVal).toFloat().coerceIn(0f, 1f),
                                animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                                label = "mom_prev_${item.name}"
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LinearWavyProgressIndicator(
                                    progress = { currentProgress },
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = FormatUtils.formatCurrency(item.currentSpent),
                                    style = MaterialTheme.typography.labelSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LinearProgressIndicator(
                                    progress = { previousProgress },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp),
                                    color = MaterialTheme.colorScheme.outline,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = FormatUtils.formatCurrency(item.previousSpent),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class TrendMonthPoint(
    val monthLabel: String,
    val primaryValue: Double,
    val secondaryValue: Double? = null
)

@Composable
fun TrendsCanvasChart(
    points: List<TrendMonthPoint>,
    chartType: ChartType,
    primaryLabel: String,
    secondaryLabel: String?,
    lang: String,
    modifier: Modifier = Modifier
) {
    val primaryColor = ChartPalette[0]
    val secondaryColor = ChartPalette[3]
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(color = primaryColor, label = primaryLabel)
            if (secondaryLabel != null) {
                LegendDot(color = secondaryColor, label = secondaryLabel)
            }
        }
        Spacer(Modifier.height(10.dp))

        if (points.isEmpty() || points.all { it.primaryValue <= 0.0 && (it.secondaryValue ?: 0.0) <= 0.0 }) {
            Text(
                text = Strings.get(lang, "dashboard.noData"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp)
            )
            return
        }

        val maxVal = max(
            1.0,
            points.maxOfOrNull { max(it.primaryValue, it.secondaryValue ?: 0.0) } ?: 1.0
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            val h = size.height
            val w = size.width
            val padTop = 10.dp.toPx()
            val padBottom = 10.dp.toPx()
            val chartH = (h - padTop - padBottom).coerceAtLeast(10f)

            for (i in 0..3) {
                val y = padTop + chartH * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val count = points.size.coerceAtLeast(1)
            val slotW = w / count
            if (chartType == ChartType.BAR) {
                val hasSecondary = secondaryLabel != null
                val barW = if (hasSecondary) (slotW * 0.28f).coerceAtMost(24.dp.toPx()) else (slotW * 0.44f).coerceAtMost(32.dp.toPx())
                points.forEachIndexed { idx, pt ->
                    val cx = slotW * idx + slotW / 2f
                    val barH1 = ((pt.primaryValue / maxVal) * chartH).toFloat().coerceAtLeast(0f)
                    val x1 = if (hasSecondary) cx - barW - 2.dp.toPx() else cx - barW / 2f
                    if (barH1 > 0f) {
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(x1, padTop + chartH - barH1),
                            size = Size(barW, barH1),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                    if (hasSecondary && pt.secondaryValue != null) {
                        val barH2 = ((pt.secondaryValue / maxVal) * chartH).toFloat().coerceAtLeast(0f)
                        if (barH2 > 0f) {
                            drawRoundRect(
                                color = secondaryColor,
                                topLeft = Offset(cx + 2.dp.toPx(), padTop + chartH - barH2),
                                size = Size(barW, barH2),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    }
                }
            } else {
                val path1 = Path()
                val path2 = Path()
                val hasSecondary = secondaryLabel != null && points.any { it.secondaryValue != null }
                points.forEachIndexed { idx, pt ->
                    val x = slotW * idx + slotW / 2f
                    val y1 = padTop + chartH - ((pt.primaryValue / maxVal) * chartH).toFloat()
                    if (idx == 0) path1.moveTo(x, y1) else path1.lineTo(x, y1)
                    if (hasSecondary) {
                        val y2 = padTop + chartH - (((pt.secondaryValue ?: 0.0) / maxVal) * chartH).toFloat()
                        if (idx == 0) path2.moveTo(x, y2) else path2.lineTo(x, y2)
                    }
                }
                if (points.size >= 2) {
                    drawPath(path = path1, color = primaryColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                    if (hasSecondary) {
                        drawPath(path = path2, color = secondaryColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
                points.forEachIndexed { idx, pt ->
                    val x = slotW * idx + slotW / 2f
                    val y1 = padTop + chartH - ((pt.primaryValue / maxVal) * chartH).toFloat()
                    drawCircle(color = primaryColor, radius = 4.5.dp.toPx(), center = Offset(x, y1))
                    if (hasSecondary) {
                        val y2 = padTop + chartH - (((pt.secondaryValue ?: 0.0) / maxVal) * chartH).toFloat()
                        drawCircle(color = secondaryColor, radius = 4.5.dp.toPx(), center = Offset(x, y2))
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(
                    text = pt.monthLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
