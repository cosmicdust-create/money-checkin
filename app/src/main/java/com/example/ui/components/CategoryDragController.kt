package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.model.CategoryDoc
import com.example.model.SubcategoryDoc
import com.example.util.FormatUtils
import com.example.util.Strings
import kotlin.math.roundToInt

sealed interface DragSource {
    data class Cat(val cat: CategoryDoc) : DragSource
    data class Sub(val cat: CategoryDoc, val sub: SubcategoryDoc) : DragSource
}

enum class DropTargetKind {
    CAT_BEFORE,
    CAT_AFTER,
    CAT_NEST,
    SUB_BEFORE,
    SUB_AFTER,
    SUB_MOVE_TO_CAT,
    PROMOTE,
    SUB_SUB_BLOCKED
}

data class DropTargetMatch(
    val kind: DropTargetKind,
    val targetCatId: String? = null,
    val targetSubId: String? = null,
    val badgeText: String = ""
)

sealed interface DragDropOutcome {
    data class ReorderCategory(val sourceCatId: String, val targetCatId: String, val insertBefore: Boolean) : DragDropOutcome
    data class NestCategory(val sourceCat: CategoryDoc, val targetCat: CategoryDoc) : DragDropOutcome
    data class ReorderSubcategory(
        val sourceSub: SubcategoryDoc,
        val targetCatId: String,
        val targetSubId: String,
        val insertBefore: Boolean
    ) : DragDropOutcome
    data class ReparentSubcategory(val sourceSub: SubcategoryDoc, val targetCat: CategoryDoc) : DragDropOutcome
    data class PromoteSubcategory(val sourceSub: SubcategoryDoc) : DragDropOutcome
    data object BlockedThirdLevel : DragDropOutcome
}

@Stable
class CategoryDragState(private val lang: String) {
    var activeSource by mutableStateOf<DragSource?>(null)
    var pointerRoot by mutableStateOf<Offset?>(null)
    var currentDrop by mutableStateOf<DropTargetMatch?>(null)

    var containerTopInRoot by mutableStateOf(0f)
    var containerBottomInRoot by mutableStateOf(0f)
    var containerOriginInRoot by mutableStateOf(Offset.Zero)

    private val catBounds = mutableStateMapOf<String, Rect>()
    private val subBounds = mutableStateMapOf<String, Pair<String, Rect>>() // subId -> (catId, rect)
    var promoteBounds by mutableStateOf<Rect?>(null)

    fun registerCatBounds(catId: String, coords: LayoutCoordinates) {
        if (coords.isAttached) {
            catBounds[catId] = coords.boundsInRoot()
        }
    }

    fun unregisterCatBounds(catId: String) {
        catBounds.remove(catId)
    }

    fun registerSubBounds(catId: String, subId: String, coords: LayoutCoordinates) {
        if (coords.isAttached) {
            subBounds[subId] = catId to coords.boundsInRoot()
        }
    }

    fun unregisterSubBounds(subId: String) {
        subBounds.remove(subId)
    }

    fun startDrag(source: DragSource, initialRootOffset: Offset) {
        activeSource = source
        pointerRoot = initialRootOffset
        evaluateTarget(initialRootOffset)
    }

    fun updateDrag(rootOffset: Offset) {
        pointerRoot = rootOffset
        evaluateTarget(rootOffset)
    }

    fun cancel() {
        activeSource = null
        pointerRoot = null
        currentDrop = null
    }

    fun finishDrag(
        allCats: List<CategoryDoc>
    ): DragDropOutcome? {
        val src = activeSource
        val drop = currentDrop
        cancel()
        if (src == null || drop == null) return null

        val catMap = allCats.associateBy { it.id }
        return when (drop.kind) {
            DropTargetKind.CAT_BEFORE, DropTargetKind.CAT_AFTER -> {
                val srcCat = (src as? DragSource.Cat)?.cat ?: return null
                val tgtId = drop.targetCatId ?: return null
                DragDropOutcome.ReorderCategory(srcCat.id, tgtId, drop.kind == DropTargetKind.CAT_BEFORE)
            }
            DropTargetKind.CAT_NEST -> {
                val srcCat = (src as? DragSource.Cat)?.cat ?: return null
                val tgtCat = drop.targetCatId?.let { catMap[it] } ?: return null
                DragDropOutcome.NestCategory(srcCat, tgtCat)
            }
            DropTargetKind.SUB_BEFORE, DropTargetKind.SUB_AFTER -> {
                val srcSub = (src as? DragSource.Sub)?.sub ?: return null
                val tgtCatId = drop.targetCatId ?: return null
                val tgtSubId = drop.targetSubId ?: return null
                DragDropOutcome.ReorderSubcategory(srcSub, tgtCatId, tgtSubId, drop.kind == DropTargetKind.SUB_BEFORE)
            }
            DropTargetKind.SUB_MOVE_TO_CAT -> {
                val srcSub = (src as? DragSource.Sub)?.sub ?: return null
                val tgtCat = drop.targetCatId?.let { catMap[it] } ?: return null
                DragDropOutcome.ReparentSubcategory(srcSub, tgtCat)
            }
            DropTargetKind.PROMOTE -> {
                val srcSub = (src as? DragSource.Sub)?.sub ?: return null
                DragDropOutcome.PromoteSubcategory(srcSub)
            }
            DropTargetKind.SUB_SUB_BLOCKED -> DragDropOutcome.BlockedThirdLevel
        }
    }

    private fun evaluateTarget(pos: Offset) {
        val src = activeSource ?: run {
            currentDrop = null
            return
        }

        if (src is DragSource.Sub) {
            val pz = promoteBounds
            if (pz != null && pz.contains(pos)) {
                currentDrop = DropTargetMatch(
                    kind = DropTargetKind.PROMOTE,
                    badgeText = Strings.get(lang, "drag.badgePromote")
                )
                return
            }

            for ((tgtSubId, pair) in subBounds) {
                val (tgtCatId, rect) = pair
                if (tgtSubId == src.sub.id) continue
                if (!rect.contains(pos)) continue

                val relY = ((pos.y - rect.top) / rect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                if (tgtCatId == src.cat.id) {
                    val before = relY < 0.5f
                    currentDrop = DropTargetMatch(
                        kind = if (before) DropTargetKind.SUB_BEFORE else DropTargetKind.SUB_AFTER,
                        targetCatId = tgtCatId,
                        targetSubId = tgtSubId,
                        badgeText = Strings.get(lang, if (before) "drag.badgeBefore" else "drag.badgeAfter")
                    )
                } else {
                    currentDrop = when {
                        relY < 0.27f -> DropTargetMatch(
                            kind = DropTargetKind.SUB_BEFORE,
                            targetCatId = tgtCatId,
                            targetSubId = tgtSubId,
                            badgeText = Strings.get(lang, "drag.badgeBefore")
                        )
                        relY > 0.73f -> DropTargetMatch(
                            kind = DropTargetKind.SUB_AFTER,
                            targetCatId = tgtCatId,
                            targetSubId = tgtSubId,
                            badgeText = Strings.get(lang, "drag.badgeAfter")
                        )
                        else -> DropTargetMatch(
                            kind = DropTargetKind.SUB_SUB_BLOCKED,
                            targetCatId = tgtCatId,
                            targetSubId = tgtSubId,
                            badgeText = "✕"
                        )
                    }
                }
                return
            }
        }

        for ((tgtCatId, rect) in catBounds) {
            if (!rect.contains(pos)) continue
            when (src) {
                is DragSource.Cat -> {
                    if (tgtCatId == src.cat.id) {
                        currentDrop = null
                        return
                    }
                    val edgeBand = minOf(rect.height * 0.24f, 68f)
                    currentDrop = when {
                        pos.y - rect.top < edgeBand -> DropTargetMatch(
                            kind = DropTargetKind.CAT_BEFORE,
                            targetCatId = tgtCatId,
                            badgeText = Strings.get(lang, "drag.badgeBefore")
                        )
                        rect.bottom - pos.y < edgeBand -> DropTargetMatch(
                            kind = DropTargetKind.CAT_AFTER,
                            targetCatId = tgtCatId,
                            badgeText = Strings.get(lang, "drag.badgeAfter")
                        )
                        else -> DropTargetMatch(
                            kind = DropTargetKind.CAT_NEST,
                            targetCatId = tgtCatId,
                            badgeText = Strings.get(lang, "drag.badgeNest")
                        )
                    }
                    return
                }
                is DragSource.Sub -> {
                    if (tgtCatId == src.cat.id) continue
                    currentDrop = DropTargetMatch(
                        kind = DropTargetKind.SUB_MOVE_TO_CAT,
                        targetCatId = tgtCatId,
                        badgeText = Strings.get(lang, "drag.badgeMove")
                    )
                    return
                }
            }
        }

        currentDrop = null
    }
}

@Composable
fun rememberCategoryDragState(lang: String): CategoryDragState {
    return remember(lang) { CategoryDragState(lang) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PromoteDropZoneBanner(
    dragState: CategoryDragState,
    lang: String,
    modifier: Modifier = Modifier
) {
    val visible = dragState.activeSource is DragSource.Sub
    val highlighted = dragState.currentDrop?.kind == DropTargetKind.PROMOTE
    LaunchedEffect(visible) {
        if (!visible) dragState.promoteBounds = null
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
            scaleIn(initialScale = 0.94f, animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
            scaleOut(targetScale = 0.94f, animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
        modifier = modifier
    ) {
        Surface(
            shape = MaterialTheme.shapes.largeIncreased,
            color = if (highlighted) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                width = if (highlighted) 2.5.dp else 1.5.dp,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            ),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        dragState.promoteBounds = coords.boundsInRoot()
                    }
                }
                .testTag("drag_promote_drop_zone")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.NorthEast,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = Strings.get(lang, "drag.promoteHint"),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DragGhostOverlay(
    dragState: CategoryDragState,
    lang: String
) {
    val src = dragState.activeSource ?: return
    val pos = dragState.pointerRoot ?: return
    val localOffset = pos - dragState.containerOriginInRoot
    val label = when (src) {
        is DragSource.Cat -> src.cat.displayName(lang)
        is DragSource.Sub -> src.sub.displayName(lang)
    }
    val badge = dragState.currentDrop?.badgeText.orEmpty()
    val isBlocked = dragState.currentDrop?.kind == DropTargetKind.SUB_SUB_BLOCKED

    Box(
        modifier = Modifier
            .zIndex(50f)
            .offset {
                IntOffset(
                    x = (localOffset.x - 100f).coerceAtLeast(16f).roundToInt(),
                    y = (localOffset.y - 72f).coerceAtLeast(16f).roundToInt()
                )
            }
    ) {
        Surface(
            shape = MaterialTheme.shapes.largeIncreased,
            color = if (isBlocked) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.inverseSurface,
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (src is DragSource.Cat) Icons.Rounded.Category
                    else Icons.Rounded.SubdirectoryArrowRight,
                    contentDescription = null,
                    tint = if (isBlocked) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = if (isBlocked) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.inverseOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (badge.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isBlocked) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmallEmphasized,
                            color = if (isBlocked) MaterialTheme.colorScheme.onError
                            else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NestConfirmationDialog(
    sourceCat: CategoryDoc,
    targetCat: CategoryDoc,
    autoBudgeting: Boolean,
    lang: String,
    onDismiss: () -> Unit,
    onConfirm: (limitAction: String, addPctToTarget: Boolean) -> Unit
) {
    var limitAction by remember { mutableStateOf("keepSubOnly") }
    var addPct by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                Strings.get(lang, "drag.nestTitle")
                    .replace("{a}", sourceCat.displayName(lang))
                    .replace("{b}", targetCat.displayName(lang)),
                style = MaterialTheme.typography.headlineSmallEmphasized
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    Strings.get(lang, "drag.nestSubcatsArchiveDesc")
                        .replace("{a}", sourceCat.displayName(lang)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val srcLimit = sourceCat.limitAmount
                if (srcLimit != null && srcLimit > 0.0) {
                    Text(
                        Strings.get(lang, "drag.limitTitle"),
                        style = MaterialTheme.typography.titleSmallEmphasized
                    )
                    Text(
                        Strings.get(lang, "drag.limitQuestion")
                            .replace("{a}", sourceCat.displayName(lang))
                            .replace("{b}", targetCat.displayName(lang))
                            .replace("{limit}", FormatUtils.formatCurrency(srcLimit)),
                        style = MaterialTheme.typography.bodySmall
                    )
                    listOf(
                        "addTarget" to Strings.get(lang, "drag.limitAddTarget")
                            .replace("{b}", targetCat.displayName(lang))
                            .replace("{a}", sourceCat.displayName(lang)),
                        "keepSubOnly" to Strings.get(lang, "drag.limitKeepSubOnly")
                            .replace("{a}", sourceCat.displayName(lang)),
                        "drop" to Strings.get(lang, "drag.limitDrop")
                            .replace("{a}", sourceCat.displayName(lang))
                    ).forEach { (key, label) ->
                        SelectableRadioRow(
                            selected = limitAction == key,
                            title = label,
                            onClick = { limitAction = key }
                        )
                    }
                }
                if (autoBudgeting && sourceCat.percentage > 0.0) {
                    Text(
                        Strings.get(lang, "drag.percentTitle"),
                        style = MaterialTheme.typography.titleSmallEmphasized
                    )
                    SelectableRadioRow(
                        selected = addPct,
                        title = Strings.get(lang, "drag.percentAdd")
                            .replace("{pct}", sourceCat.percentage.toInt().toString())
                            .replace("{b}", targetCat.displayName(lang)),
                        onClick = { addPct = true }
                    )
                    SelectableRadioRow(
                        selected = !addPct,
                        title = Strings.get(lang, "drag.percentRedistribute"),
                        onClick = { addPct = false }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(limitAction, addPct) },
                shapes = ButtonDefaults.shapes()
            ) {
                Text(Strings.get(lang, "modal.confirm"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(Strings.get(lang, "modal.cancel"))
            }
        }
    )
}
