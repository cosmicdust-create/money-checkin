package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.model.CategoryDoc
import com.example.model.SubcategoryDoc
import com.example.util.FormatUtils
import com.example.util.Strings
import com.example.viewmodel.BudgetSnapshot
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CategoryManagerSheet(
    snapshot: BudgetSnapshot,
    lang: String,
    onDismiss: () -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (CategoryDoc, String) -> Unit,
    onAddSubcategory: (CategoryDoc, String) -> Unit,
    onRenameSubcategory: (SubcategoryDoc, String) -> Unit,
    onMoveCategoryStep: (List<CategoryDoc>, Int, Int) -> Unit,
    onMoveSubcategoryStep: (List<SubcategoryDoc>, Int, Int) -> Unit,
    onReorderCategoryByDrag: (sourceCatId: String, targetCatId: String, insertBefore: Boolean) -> Unit,
    onReorderSubcategoryByDrag: (sourceSub: SubcategoryDoc, targetCatId: String, targetSubId: String, insertBefore: Boolean) -> Unit,
    onBlockedThirdLevel: () -> Unit,
    onOpenCatLimit: (CategoryDoc) -> Unit,
    onOpenSubLimit: (CategoryDoc, SubcategoryDoc) -> Unit,
    onDeleteCategory: (CategoryDoc, moveToCatId: String?) -> Unit,
    onDeleteSubcategory: (SubcategoryDoc) -> Unit,
    onNestCategoryInto: (source: CategoryDoc, target: CategoryDoc, limitAction: String, addPct: Boolean) -> Unit,
    onReparentSubcategory: (sub: SubcategoryDoc, target: CategoryDoc) -> Unit,
    onPromoteSubcategory: (sub: SubcategoryDoc) -> Unit,
    onRestoreCategory: (CategoryDoc) -> Unit,
    onRestoreSubcategory: (SubcategoryDoc) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler { onDismiss() }

    val activeCats = remember(snapshot.categories) { snapshot.activeCategories }
    val archivedCats = remember(snapshot.categories) { snapshot.archivedCategories }
    val archivedSubs = remember(snapshot.subcategories) { snapshot.subcategories.filter { it.archived } }

    var newCatName by remember { mutableStateOf("") }
    var renameCatTarget by remember { mutableStateOf<CategoryDoc?>(null) }
    var renameSubTarget by remember { mutableStateOf<SubcategoryDoc?>(null) }
    var addSubForCat by remember { mutableStateOf<CategoryDoc?>(null) }
    var deleteCatTarget by remember { mutableStateOf<CategoryDoc?>(null) }
    var nestSourceCat by remember { mutableStateOf<CategoryDoc?>(null) }
    var dragNestPair by remember { mutableStateOf<Pair<CategoryDoc, CategoryDoc>?>(null) }
    var reparentSubTarget by remember { mutableStateOf<SubcategoryDoc?>(null) }
    var showArchived by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val dragState = rememberCategoryDragState(lang)
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(dragState.activeSource, dragState.pointerRoot) {
        while (dragState.activeSource != null) {
            val y = dragState.pointerRoot?.y
            val top = dragState.containerTopInRoot
            val bottom = dragState.containerBottomInRoot
            if (y != null && bottom > top) {
                val threshold = 110f
                when {
                    y < top + threshold -> scrollState.scrollBy(-16f)
                    y > bottom - threshold -> scrollState.scrollBy(16f)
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
                dragNestPair = outcome.sourceCat to outcome.targetCat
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Box(
            modifier = Modifier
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState, enabled = dragState.activeSource == null)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    Strings.get(lang, "context.manage"),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )

                PromoteDropZoneBanner(
                    dragState = dragState,
                    lang = lang
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newCatName,
                        onValueChange = { newCatName = it.take(60) },
                        label = { Text(Strings.get(lang, "category.addCategory")) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val clean = newCatName.trim()
                            if (clean.isNotEmpty()) {
                                onAddCategory(clean)
                                newCatName = ""
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("add_category_confirm_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = Strings.get(lang, "category.addCategory"))
                    }
                }

                activeCats.forEachIndexed { cIdx, cat ->
                    val subs = snapshot.activeSubcategoriesFor(cat.id)
                    var menuOpen by remember { mutableStateOf(false) }

                    val isDraggingSelf = (dragState.activeSource as? DragSource.Cat)?.cat?.id == cat.id
                    val dropMatch = dragState.currentDrop
                    val isDropBefore = dropMatch?.kind == DropTargetKind.CAT_BEFORE && dropMatch.targetCatId == cat.id
                    val isDropAfter = dropMatch?.kind == DropTargetKind.CAT_AFTER && dropMatch.targetCatId == cat.id
                    val isDropCenter = (dropMatch?.kind == DropTargetKind.CAT_NEST || dropMatch?.kind == DropTargetKind.SUB_MOVE_TO_CAT) &&
                        dropMatch.targetCatId == cat.id

                    var catHandleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                    DisposableEffect(cat.id) {
                        onDispose { dragState.unregisterCatBounds(cat.id) }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = MaterialTheme.shapes.largeIncreased,
                            color = if (isDropCenter) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = if (isDropCenter) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (isDraggingSelf) 0.45f else 1f)
                                .onGloballyPositioned { coords ->
                                    dragState.registerCatBounds(cat.id, coords)
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .onGloballyPositioned { catHandleCoords = it }
                                            .pointerInput(cat.id) {
                                                detectDragGestures(
                                                    onDragStart = { localOffset ->
                                                        val coords = catHandleCoords ?: return@detectDragGestures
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
                                                        val coords = catHandleCoords ?: return@detectDragGestures
                                                        if (coords.isAttached) {
                                                            dragState.updateDrag(coords.localToRoot(change.position))
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        handleDropOutcome(dragState.finishDrag(snapshot.categories))
                                                    },
                                                    onDragCancel = { dragState.cancel() }
                                                )
                                            }
                                            .testTag("mgr_drag_cat_${cat.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.DragHandle,
                                            contentDescription = Strings.get(lang, "drag.hintHome"),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.displayName(lang),
                                            style = MaterialTheme.typography.titleSmallEmphasized
                                        )
                                        Text(
                                            text = "${subs.size} ${Strings.get(lang, "main.subcategoriesCount")}" +
                                                (cat.limitAmount?.let { " · ${FormatUtils.formatCurrency(it)}" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveCategoryStep(activeCats, cIdx, -1) },
                                        enabled = cIdx > 0,
                                        shapes = IconButtonDefaults.shapes()
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = Strings.get(lang, "context.moveUp"))
                                    }
                                    IconButton(
                                        onClick = { onMoveCategoryStep(activeCats, cIdx, 1) },
                                        enabled = cIdx < activeCats.lastIndex,
                                        shapes = IconButtonDefaults.shapes()
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = Strings.get(lang, "context.moveDown"))
                                    }
                                    IconButton(
                                        onClick = { menuOpen = true },
                                        shapes = IconButtonDefaults.shapes()
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = Strings.get(lang, "context.manage"))
                                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                                text = { Text(Strings.get(lang, "context.rename")) },
                                                onClick = { menuOpen = false; renameCatTarget = cat }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                                text = { Text(Strings.get(lang, "context.addSub")) },
                                                onClick = { menuOpen = false; addSubForCat = cat }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(Strings.get(lang, "context.setLimit")) },
                                                onClick = { menuOpen = false; onOpenCatLimit(cat) }
                                            )
                                            if (activeCats.size >= 2) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.SubdirectoryArrowRight, null) },
                                                    text = { Text(Strings.get(lang, "context.nestInto")) },
                                                    onClick = { menuOpen = false; nestSourceCat = cat }
                                                )
                                            }
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                                text = { Text(Strings.get(lang, "context.delete"), color = MaterialTheme.colorScheme.error) },
                                                onClick = { menuOpen = false; deleteCatTarget = cat }
                                            )
                                        }
                                    }
                                }

                                if (subs.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                    subs.forEachIndexed { sIdx, sub ->
                                        var subMenuOpen by remember { mutableStateOf(false) }
                                        val isDraggingSub = (dragState.activeSource as? DragSource.Sub)?.sub?.id == sub.id
                                        val subDropBefore = dropMatch?.kind == DropTargetKind.SUB_BEFORE && dropMatch.targetSubId == sub.id
                                        val subDropAfter = dropMatch?.kind == DropTargetKind.SUB_AFTER && dropMatch.targetSubId == sub.id
                                        val subDropBlocked = dropMatch?.kind == DropTargetKind.SUB_SUB_BLOCKED && dropMatch.targetSubId == sub.id
                                        var subHandleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                                        DisposableEffect(sub.id) {
                                            onDispose { dragState.unregisterSubBounds(sub.id) }
                                        }

                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = if (subDropBlocked) MaterialTheme.colorScheme.errorContainer
                                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                                border = if (subDropBlocked) BorderStroke(1.5.dp, MaterialTheme.colorScheme.error) else null,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .alpha(if (isDraggingSub) 0.45f else 1f)
                                                    .onGloballyPositioned { coords ->
                                                        dragState.registerSubBounds(cat.id, sub.id, coords)
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .minimumInteractiveComponentSize()
                                                            .onGloballyPositioned { subHandleCoords = it }
                                                            .pointerInput(sub.id) {
                                                                detectDragGestures(
                                                                    onDragStart = { localOffset ->
                                                                        val coords = subHandleCoords ?: return@detectDragGestures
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
                                                                        val coords = subHandleCoords ?: return@detectDragGestures
                                                                        if (coords.isAttached) {
                                                                            dragState.updateDrag(coords.localToRoot(change.position))
                                                                        }
                                                                    },
                                                                    onDragEnd = {
                                                                        handleDropOutcome(dragState.finishDrag(snapshot.categories))
                                                                    },
                                                                    onDragCancel = { dragState.cancel() }
                                                                )
                                                            }
                                                            .testTag("mgr_drag_sub_${sub.id}"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.DragHandle,
                                                            contentDescription = Strings.get(lang, "drag.hintHome"),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }

                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            sub.displayName(lang),
                                                            style = MaterialTheme.typography.bodyMediumEmphasized
                                                        )
                                                        sub.limitAmount?.let { lim ->
                                                            Text(
                                                                "${Strings.get(lang, "main.limit")}: ${FormatUtils.formatCurrency(lim)}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { onMoveSubcategoryStep(subs, sIdx, -1) },
                                                        enabled = sIdx > 0,
                                                        shapes = IconButtonDefaults.shapes()
                                                    ) {
                                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = Strings.get(lang, "context.moveUp"))
                                                    }
                                                    IconButton(
                                                        onClick = { onMoveSubcategoryStep(subs, sIdx, 1) },
                                                        enabled = sIdx < subs.lastIndex,
                                                        shapes = IconButtonDefaults.shapes()
                                                    ) {
                                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = Strings.get(lang, "context.moveDown"))
                                                    }
                                                    IconButton(
                                                        onClick = { subMenuOpen = true },
                                                        shapes = IconButtonDefaults.shapes()
                                                    ) {
                                                        Icon(Icons.Rounded.MoreVert, contentDescription = Strings.get(lang, "context.manage"))
                                                        DropdownMenu(expanded = subMenuOpen, onDismissRequest = { subMenuOpen = false }) {
                                                            DropdownMenuItem(
                                                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                                                text = { Text(Strings.get(lang, "context.rename")) },
                                                                onClick = { subMenuOpen = false; renameSubTarget = sub }
                                                            )
                                                            DropdownMenuItem(
                                                                text = { Text(Strings.get(lang, "context.setLimit")) },
                                                                onClick = { subMenuOpen = false; onOpenSubLimit(cat, sub) }
                                                            )
                                                            if (activeCats.size >= 2) {
                                                                DropdownMenuItem(
                                                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null) },
                                                                    text = { Text(Strings.get(lang, "context.moveToCategory")) },
                                                                    onClick = { subMenuOpen = false; reparentSubTarget = sub }
                                                                )
                                                            }
                                                            DropdownMenuItem(
                                                                leadingIcon = { Icon(Icons.Rounded.NorthEast, null) },
                                                                text = { Text(Strings.get(lang, "context.promoteToMain")) },
                                                                onClick = { subMenuOpen = false; onPromoteSubcategory(sub) }
                                                            )
                                                            DropdownMenuItem(
                                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                                                text = { Text(Strings.get(lang, "context.delete"), color = MaterialTheme.colorScheme.error) },
                                                                onClick = { subMenuOpen = false; onDeleteSubcategory(sub) }
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            if (subDropBefore) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .fillMaxWidth()
                                                        .offset(y = (-4).dp)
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
                                                        .offset(y = 4.dp)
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

                        if (isDropBefore) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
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
                                    .offset(y = 6.dp)
                                    .height(4.dp)
                                    .zIndex(2f)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }

                val totalArchived = archivedCats.size + archivedSubs.size
                if (totalArchived > 0) {
                    val archivedChevron by animateFloatAsState(
                        targetValue = if (showArchived) 180f else 0f,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "archived_chevron"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showArchived = !showArchived },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                Strings.get(lang, "category.showArchived").replace("{count}", totalArchived.toString()),
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.graphicsLayer { rotationZ = archivedChevron }
                            )
                        }

                        AnimatedVisibility(
                            visible = showArchived,
                            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                archivedCats.forEach { cat ->
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    cat.displayName(lang),
                                                    style = MaterialTheme.typography.titleSmallEmphasized
                                                )
                                                Text(
                                                    Strings.get(lang, "category.archivedMainTag"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            TextButton(
                                                onClick = { onRestoreCategory(cat) },
                                                shapes = ButtonDefaults.shapes()
                                            ) {
                                                Icon(Icons.Rounded.Restore, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text(Strings.get(lang, "category.restore"))
                                            }
                                        }
                                    }
                                }
                                archivedSubs.forEach { sub ->
                                    val parentName = snapshot.categories.firstOrNull { it.id == sub.categoryId }?.displayName(lang) ?: ""
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    sub.displayName(lang),
                                                    style = MaterialTheme.typography.titleSmallEmphasized
                                                )
                                                Text(
                                                    Strings.get(lang, "category.archivedSubTag").replace("{parent}", parentName),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            TextButton(
                                                onClick = { onRestoreSubcategory(sub) },
                                                shapes = ButtonDefaults.shapes()
                                            ) {
                                                Icon(Icons.Rounded.Restore, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text(Strings.get(lang, "category.restore"))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            DragGhostOverlay(dragState = dragState, lang = lang)
        }
    }

    renameCatTarget?.let { cat ->
        SingleTextPromptDialog(
            title = Strings.get(lang, "context.rename"),
            label = Strings.get(lang, "category.newName"),
            initial = cat.displayName(lang),
            lang = lang,
            onDismiss = { renameCatTarget = null },
            onConfirm = { newName ->
                onRenameCategory(cat, newName)
                renameCatTarget = null
            }
        )
    }

    renameSubTarget?.let { sub ->
        SingleTextPromptDialog(
            title = Strings.get(lang, "context.rename"),
            label = Strings.get(lang, "category.newName"),
            initial = sub.displayName(lang),
            lang = lang,
            onDismiss = { renameSubTarget = null },
            onConfirm = { newName ->
                onRenameSubcategory(sub, newName)
                renameSubTarget = null
            }
        )
    }

    addSubForCat?.let { cat ->
        SingleTextPromptDialog(
            title = "${Strings.get(lang, "category.addSubcategory")} · ${cat.displayName(lang)}",
            label = Strings.get(lang, "prompt.subcategoryName"),
            initial = "",
            lang = lang,
            onDismiss = { addSubForCat = null },
            onConfirm = { subName ->
                onAddSubcategory(cat, subName)
                addSubForCat = null
            }
        )
    }

    deleteCatTarget?.let { cat ->
        val hasTx = snapshot.transactions.any { it.categoryId == cat.id }
        val otherCats = activeCats.filter { it.id != cat.id }
        var moveTargetId by remember { mutableStateOf(otherCats.firstOrNull()?.id) }
        var archiveInstead by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { deleteCatTarget = null },
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    "${Strings.get(lang, "category.delete")} · ${cat.displayName(lang)}",
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            },
            text = {
                if (!hasTx) {
                    Text(Strings.get(lang, "category.deleteConfirm"))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(Strings.get(lang, "category.deleteWithTx"))
                        SelectableRadioRow(
                            selected = archiveInstead,
                            title = Strings.get(lang, "category.archiveCategory"),
                            onClick = { archiveInstead = true }
                        )
                        if (otherCats.isNotEmpty()) {
                            SelectableRadioRow(
                                selected = !archiveInstead,
                                title = Strings.get(lang, "category.moveTransactions"),
                                onClick = { archiveInstead = false }
                            )
                            if (!archiveInstead) {
                                otherCats.forEach { opt ->
                                    SelectableRadioRow(
                                        selected = moveTargetId == opt.id,
                                        title = opt.displayName(lang),
                                        onClick = { moveTargetId = opt.id }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(cat, if (hasTx && !archiveInstead) moveTargetId else null)
                        deleteCatTarget = null
                    },
                    shapes = ButtonDefaults.shapes()
                ) { Text(Strings.get(lang, "modal.confirm")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteCatTarget = null },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        )
    }

    nestSourceCat?.let { sourceCat ->
        val candidates = activeCats.filter { it.id != sourceCat.id }
        var targetCat by remember { mutableStateOf(candidates.firstOrNull()) }
        var limitAction by remember { mutableStateOf("keepSubOnly") }
        var addPct by remember { mutableStateOf(true) }

        if (targetCat != null) {
            AlertDialog(
                onDismissRequest = { nestSourceCat = null },
                shape = MaterialTheme.shapes.extraLarge,
                title = {
                    Text(
                        Strings.get(lang, "drag.nestTitle")
                            .replace("{a}", sourceCat.displayName(lang))
                            .replace("{b}", targetCat!!.displayName(lang)),
                        style = MaterialTheme.typography.headlineSmallEmphasized
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            Strings.get(lang, "category.selectTarget"),
                            style = MaterialTheme.typography.titleSmallEmphasized
                        )
                        candidates.forEach { cand ->
                            SelectableRadioRow(
                                selected = targetCat?.id == cand.id,
                                title = cand.displayName(lang),
                                onClick = { targetCat = cand }
                            )
                        }
                        Text(
                            Strings.get(lang, "drag.nestSubcatsArchiveDesc").replace("{a}", sourceCat.displayName(lang)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if ((sourceCat.limitAmount ?: 0.0) > 0.0) {
                            Text(
                                Strings.get(lang, "drag.limitTitle"),
                                style = MaterialTheme.typography.titleSmallEmphasized
                            )
                            listOf(
                                "addTarget" to Strings.get(lang, "drag.limitAddTarget")
                                    .replace("{b}", targetCat!!.displayName(lang))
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
                        if (snapshot.userSettings?.autoBudgeting == true && sourceCat.percentage > 0.0) {
                            Text(
                                Strings.get(lang, "drag.percentTitle"),
                                style = MaterialTheme.typography.titleSmallEmphasized
                            )
                            SelectableRadioRow(
                                selected = addPct,
                                title = Strings.get(lang, "drag.percentAdd")
                                    .replace("{pct}", sourceCat.percentage.toInt().toString())
                                    .replace("{b}", targetCat!!.displayName(lang)),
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
                        onClick = {
                            targetCat?.let { tgt ->
                                onNestCategoryInto(sourceCat, tgt, limitAction, addPct)
                            }
                            nestSourceCat = null
                        },
                        shapes = ButtonDefaults.shapes()
                    ) { Text(Strings.get(lang, "modal.confirm")) }
                },
                dismissButton = {
                    TextButton(
                        onClick = { nestSourceCat = null },
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(Strings.get(lang, "modal.cancel"))
                    }
                }
            )
        }
    }

    dragNestPair?.let { (srcCat, tgtCat) ->
        NestConfirmationDialog(
            sourceCat = srcCat,
            targetCat = tgtCat,
            autoBudgeting = snapshot.userSettings?.autoBudgeting == true,
            lang = lang,
            onDismiss = { dragNestPair = null },
            onConfirm = { limitAction, addPct ->
                onNestCategoryInto(srcCat, tgtCat, limitAction, addPct)
                dragNestPair = null
            }
        )
    }

    reparentSubTarget?.let { sub ->
        val candidates = activeCats.filter { it.id != sub.categoryId }
        var targetCat by remember { mutableStateOf(candidates.firstOrNull()) }
        AlertDialog(
            onDismissRequest = { reparentSubTarget = null },
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    "${Strings.get(lang, "context.moveToCategory")} · ${sub.displayName(lang)}",
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    candidates.forEach { cand ->
                        SelectableRadioRow(
                            selected = targetCat?.id == cand.id,
                            title = cand.displayName(lang),
                            onClick = { targetCat = cand }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        targetCat?.let { tgt -> onReparentSubcategory(sub, tgt) }
                        reparentSubTarget = null
                    },
                    shapes = ButtonDefaults.shapes()
                ) { Text(Strings.get(lang, "modal.confirm")) }
            },
            dismissButton = {
                TextButton(
                    onClick = { reparentSubTarget = null },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(Strings.get(lang, "modal.cancel"))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SingleTextPromptDialog(
    title: String,
    label: String,
    initial: String,
    lang: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title, style = MaterialTheme.typography.headlineSmallEmphasized) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                label = { Text(label) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = text.trim()
                    if (clean.isNotEmpty()) onConfirm(clean)
                },
                shapes = ButtonDefaults.shapes()
            ) { Text(Strings.get(lang, "modal.save")) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes()
            ) { Text(Strings.get(lang, "modal.cancel")) }
        }
    )
}
