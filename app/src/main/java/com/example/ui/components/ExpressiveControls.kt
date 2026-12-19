package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class ConnectedToggleOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val selectedIcon: ImageVector? = null,
    val testTag: String? = null
)

/**
 * Material 3 Expressive single-select Connected Button Group built with ToggleButton
 * and ButtonGroupDefaults connected morphing shapes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun <T> ConnectedToggleGroup(
    options: List<ConnectedToggleOption<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    equalWidth: Boolean = false,
    showCheckOnSelected: Boolean = true
) {
    if (options.isEmpty()) return

    if (equalWidth) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            options.forEachIndexed { index, option ->
                val isSelected = selected == option.value
                val shapes = when {
                    options.size == 1 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
                val itemModifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton }
                    .let { base -> if (option.testTag != null) base.testTag(option.testTag) else base }

                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = { onSelected(option.value) },
                    shapes = shapes,
                    modifier = itemModifier
                ) {
                    ConnectedToggleContent(
                        option = option,
                        isSelected = isSelected,
                        showCheckOnSelected = showCheckOnSelected
                    )
                }
            }
        }
    } else {
        FlowRow(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEachIndexed { index, option ->
                val isSelected = selected == option.value
                val shapes = when {
                    options.size == 1 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
                val itemModifier = Modifier
                    .semantics { role = Role.RadioButton }
                    .let { base -> if (option.testTag != null) base.testTag(option.testTag) else base }

                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = { onSelected(option.value) },
                    shapes = shapes,
                    modifier = itemModifier
                ) {
                    ConnectedToggleContent(
                        option = option,
                        isSelected = isSelected,
                        showCheckOnSelected = showCheckOnSelected
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ConnectedToggleContent(
    option: ConnectedToggleOption<T>,
    isSelected: Boolean,
    showCheckOnSelected: Boolean
) {
    val activeIcon = when {
        isSelected && option.selectedIcon != null -> option.selectedIcon
        isSelected && showCheckOnSelected -> option.icon ?: Icons.Rounded.Check
        else -> option.icon
    }
    if (activeIcon != null) {
        Icon(
            imageVector = activeIcon,
            contentDescription = null,
            modifier = Modifier.size(ToggleButtonDefaults.IconSize)
        )
        Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
    }
    Text(
        text = option.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Full-row accessible radio selection item with >= 48.dp touch target and M3E container tinting.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SelectableRadioRow(
    selected: Boolean,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = null
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = if (selected) MaterialTheme.typography.bodyMediumEmphasized
                    else MaterialTheme.typography.bodyMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * M3E Extra Small action/preset button replacing legacy SuggestionChip or plain TextButton presets.
 * Preserves 48.dp minimum interactive touch target while keeping compact M3E Extra Small visual height.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExtraSmallPresetButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val size = ButtonDefaults.ExtraSmallContainerHeight
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = leadingIcon != null),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = size)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.iconSizeFor(size))
            )
            Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(size)))
        }
        Text(
            text = label,
            style = ButtonDefaults.textStyleFor(size),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
