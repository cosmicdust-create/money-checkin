package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.EntryMethod
import com.example.model.OnboardingSetupChoice
import com.example.ui.theme.LocalSemanticColors
import com.example.util.Strings

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingOverlay(
    currentLanguage: String,
    currentEntryMethod: EntryMethod,
    isMutating: Boolean,
    onLanguageSelected: (String) -> Unit,
    onEntryMethodSelected: (EntryMethod) -> Unit,
    onComplete: (OnboardingSetupChoice, Boolean) -> Unit
) {
    val semantic = LocalSemanticColors.current
    var step by remember { mutableIntStateOf(0) }
    var setupChoice by remember { mutableStateOf(OnboardingSetupChoice.SAMPLE) }
    var autoBudgeting by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0..4) {
                        val width by animateDpAsState(
                            targetValue = if (i == step) 28.dp else 8.dp,
                            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                            label = "step_dot_width_$i"
                        )
                        val color by animateColorAsState(
                            targetValue = if (i <= step) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "step_dot_color_$i"
                        )
                        Box(
                            modifier = Modifier
                                .size(width = width, height = 8.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                    }
                }
                TextButton(
                    onClick = { onComplete(OnboardingSetupChoice.SUGGESTED, false) },
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("onboarding_skip_btn")
                ) {
                    Text(Strings.get(currentLanguage, "onboarding.skip"))
                }
            }

            AnimatedContent(
                targetState = step,
                label = "onboarding_step_content"
            ) { targetStep ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (targetStep) {
                        0 -> {
                            Surface(
                                shape = MaterialTheme.shapes.extraLarge,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Brush.linearGradient(semantic.heroGradient))
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        text = Strings.get(currentLanguage, "onboarding.welcome"),
                                        style = MaterialTheme.typography.headlineSmallEmphasized,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = Strings.get(currentLanguage, "onboarding.intro"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        1 -> {
                            Text(
                                text = Strings.get(currentLanguage, "onboarding.setupChoice"),
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.AutoAwesome,
                                title = Strings.get(currentLanguage, "onboarding.sample"),
                                subtitle = if (currentLanguage == "vi") "Bao gồm danh mục, giao dịch & lịch sử mẫu" else "Includes sample categories, spendings & history",
                                selected = setupChoice == OnboardingSetupChoice.SAMPLE,
                                onClick = { setupChoice = OnboardingSetupChoice.SAMPLE }
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.CheckCircle,
                                title = Strings.get(currentLanguage, "onboarding.suggested"),
                                subtitle = if (currentLanguage == "vi") "7 danh mục phổ biến sẵn sàng để sử dụng" else "7 popular categories ready for your spendings",
                                selected = setupChoice == OnboardingSetupChoice.SUGGESTED,
                                onClick = { setupChoice = OnboardingSetupChoice.SUGGESTED }
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.Inbox,
                                title = Strings.get(currentLanguage, "onboarding.empty"),
                                subtitle = if (currentLanguage == "vi") "Tự tạo danh mục theo ý bạn" else "Create your own categories from scratch",
                                selected = setupChoice == OnboardingSetupChoice.EMPTY,
                                onClick = { setupChoice = OnboardingSetupChoice.EMPTY }
                            )
                        }
                        2 -> {
                            Text(
                                text = Strings.get(currentLanguage, "onboarding.languageChoice"),
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.Language,
                                title = "Tiếng Việt",
                                subtitle = "Định dạng VND (1.000 ₫) • Giao diện tiếng Việt",
                                selected = currentLanguage == "vi",
                                onClick = { onLanguageSelected("vi") }
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.Language,
                                title = "English",
                                subtitle = "VND format (1.000 ₫) • English interface",
                                selected = currentLanguage == "en",
                                onClick = { onLanguageSelected("en") }
                            )
                        }
                        3 -> {
                            Text(
                                text = Strings.get(currentLanguage, "onboarding.entryChoice"),
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.TouchApp,
                                title = Strings.get(currentLanguage, "settings.entryFloating"),
                                subtitle = Strings.get(currentLanguage, "settings.entryFloatingDesc"),
                                selected = currentEntryMethod == EntryMethod.FLOATING,
                                onClick = { onEntryMethodSelected(EntryMethod.FLOATING) }
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.AddCircleOutline,
                                title = Strings.get(currentLanguage, "settings.entryPlus"),
                                subtitle = Strings.get(currentLanguage, "settings.entryPlusDesc"),
                                selected = currentEntryMethod == EntryMethod.PLUS,
                                onClick = { onEntryMethodSelected(EntryMethod.PLUS) }
                            )
                        }
                        4 -> {
                            Text(
                                text = Strings.get(currentLanguage, "onboarding.autoBudgeting"),
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.PieChart,
                                title = Strings.get(currentLanguage, "onboarding.yes"),
                                subtitle = Strings.get(currentLanguage, "settings.autoBudgetingDesc"),
                                selected = autoBudgeting,
                                onClick = { autoBudgeting = true }
                            )
                            OnboardingOptionCard(
                                icon = Icons.Rounded.CheckCircle,
                                title = Strings.get(currentLanguage, "onboarding.no"),
                                subtitle = if (currentLanguage == "vi") "Tự đặt hạn mức hoặc theo dõi tự do" else "Set manual limits or track freely",
                                selected = !autoBudgeting,
                                onClick = { autoBudgeting = false }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        enabled = !isMutating,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .weight(1f)
                            .height(ButtonDefaults.MediumContainerHeight)
                    ) {
                        Text(Strings.get(currentLanguage, "main.prevMonth"))
                    }
                }
                Button(
                    onClick = {
                        if (step < 4) step++ else onComplete(setupChoice, autoBudgeting)
                    },
                    enabled = !isMutating,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .height(ButtonDefaults.MediumContainerHeight)
                        .testTag("onboarding_next_btn")
                ) {
                    if (isMutating) {
                        LoadingIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            text = if (step < 4) Strings.get(currentLanguage, "onboarding.next")
                            else Strings.get(currentLanguage, "onboarding.finish"),
                            style = MaterialTheme.typography.labelLargeEmphasized
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OnboardingOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = if (selected) MaterialTheme.typography.titleSmallEmphasized
                    else MaterialTheme.typography.titleSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RadioButton(selected = selected, onClick = null)
        }
    }
}
