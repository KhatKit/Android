package heizige.kk.khatkit.app.core.ui.components.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.core.ReasoningLevel
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiStepSlider
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiRollText
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold

private val levels = ReasoningLevel.entries

/** All entry points keep the same sheet mounted so closing can finish its animation. */
@Composable
fun ReasoningButton(
    modifier: Modifier = Modifier,
    onlyIcon: Boolean = false,
    @Suppress("UNUSED_PARAMETER") chip: Boolean = false,
    reasoningLevel: ReasoningLevel,
    onUpdateReasoningLevel: (ReasoningLevel) -> Unit,
    /** 自定义入口，保留思考等级的无障碍语义与同一个选择面板。 */
    button: (@Composable (Modifier, Boolean, () -> Unit) -> Unit)? = null,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.reasoning_picker_title)
    val levelLabel = reasoningLevel.label()
    val semantics = modifier
        .heightIn(min = 44.dp)
        .semantics {
            contentDescription = title
            stateDescription = levelLabel
        }

    if (button != null) {
        button(semantics, reasoningLevel.isEnabled) { showPicker = true }
    } else if (onlyIcon) {
        MochiIconButton(
            onClick = { showPicker = true },
            modifier = semantics,
            style = if (reasoningLevel.isEnabled) MochiButtonStyle.Tonal else MochiButtonStyle.Text,
            size = 44.dp,
        ) {
            MochiIonicon(reasoningLevel.iconName(), contentDescription = null)
        }
    } else {
        MochiChip(
            label = title,
            selected = reasoningLevel.isEnabled,
            onClick = { showPicker = true },
            modifier = semantics,
            leadingIcon = { MochiIonicon(reasoningLevel.iconName(), size = 18.dp) },
            labelContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MochiTheme.textStyles.subhead)
                    MochiBlurText(levelLabel, style = MochiTheme.textStyles.subhead)
                }
            },
        )
    }

    ReasoningPicker(
        reasoningLevel = reasoningLevel,
        visible = showPicker,
        onDismissRequest = { showPicker = false },
        onUpdateReasoningLevel = onUpdateReasoningLevel,
    )
}

/** A single tappable settings row, with the saved level visible before opening. */
@Composable
fun ReasoningSettingRow(
    reasoningLevel: ReasoningLevel,
    onUpdateReasoningLevel: (ReasoningLevel) -> Unit,
    title: String = stringResource(R.string.reasoning_picker_title),
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    MochiListRow(
        title = title,
        value = reasoningLevel.label(),
        onClick = { showPicker = true },
    )
    ReasoningPicker(
        reasoningLevel = reasoningLevel,
        visible = showPicker,
        onDismissRequest = { showPicker = false },
        onUpdateReasoningLevel = onUpdateReasoningLevel,
    )
}

@Composable
fun ReasoningPicker(
    reasoningLevel: ReasoningLevel,
    onDismissRequest: () -> Unit = {},
    onUpdateReasoningLevel: (ReasoningLevel) -> Unit,
    visible: Boolean = true,
) {
    val state = rememberMochiSheetState()
    var selectedIndex by rememberSaveable { mutableIntStateOf(levels.indexOf(reasoningLevel).coerceAtLeast(0)) }
    LaunchedEffect(reasoningLevel, visible) { selectedIndex = levels.indexOf(reasoningLevel).coerceAtLeast(0) }
    LaunchedEffect(visible) { if (visible) state.show() else state.hide() }

    MochiSheet(state = state, onDismiss = onDismissRequest) {
        KkSheetScaffold(
            header = {
                KkSheetHeader(
                    title = stringResource(R.string.reasoning_picker_title),
                    actions = {
                        MochiBarButton(text = stringResource(R.string.confirm), onClick = { state.hide() }, navId = "sheet.trailing")
                    },
                )
            },
            onDismiss = { state.hide() },
        ) {
            val selectedLevel = levels[selectedIndex]
            val selectedLabel = selectedLevel.label()
            var forward by remember { mutableStateOf(true) }
            MochiListSection(
                footer = stringResource(R.string.reasoning_picker_hint),
                // The changing description already owns its animated height.
                animateHeight = false,
            ) {
                Column(modifier = Modifier.padding(MochiListDefaults.RowPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    MochiRollText(
                        text = selectedLabel,
                        forward = forward,
                        style = MochiTheme.textStyles.titleLarge.emphasized(),
                        color = MochiTheme.colorScheme.primary,
                    )
                    ReasoningStepSlider(
                        value = selectedIndex,
                        label = selectedLabel,
                        onValueChange = { index ->
                            if (selectedIndex != index) {
                                forward = index > selectedIndex
                                selectedIndex = index
                                onUpdateReasoningLevel(levels[index])
                            }
                        },
                        count = levels.size,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            stringResource(R.string.reasoning_off),
                            style = MochiTheme.textStyles.footnote,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(R.string.reasoning_max),
                            style = MochiTheme.textStyles.footnote,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MochiBlurText(
                        text = selectedLevel.description(),
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReasoningStepSlider(value: Int, label: String, count: Int, onValueChange: (Int) -> Unit) {
    val title = stringResource(R.string.reasoning_picker_title)
    MochiStepSlider(
        value = value,
        onValueChange = onValueChange,
        count = count,
        highValueEffects = true,
        reduceMotion = rememberKkReduceMotion(),
        modifier = Modifier.semantics {
            contentDescription = title
            stateDescription = label
        },
    )
}

private fun ReasoningLevel.iconName(): String = when (this) {
    ReasoningLevel.OFF -> "bulb-outline"
    ReasoningLevel.AUTO -> "options-outline"
    else -> "bulb"
}

@Composable
internal fun ReasoningLevel.label(): String = stringResource(
    when (this) {
        ReasoningLevel.OFF -> R.string.reasoning_off
        ReasoningLevel.AUTO -> R.string.reasoning_auto
        ReasoningLevel.LOW -> R.string.reasoning_light
        ReasoningLevel.MEDIUM -> R.string.reasoning_medium
        ReasoningLevel.HIGH -> R.string.reasoning_heavy
        ReasoningLevel.XHIGH -> R.string.reasoning_xhigh
        ReasoningLevel.MAX -> R.string.reasoning_max
    }
)

@Composable
private fun ReasoningLevel.description(): String = stringResource(
    when (this) {
        ReasoningLevel.OFF -> R.string.reasoning_off_desc
        ReasoningLevel.AUTO -> R.string.reasoning_auto_desc
        ReasoningLevel.LOW -> R.string.reasoning_light_desc
        ReasoningLevel.MEDIUM -> R.string.reasoning_medium_desc
        ReasoningLevel.HIGH -> R.string.reasoning_heavy_desc
        ReasoningLevel.XHIGH -> R.string.reasoning_xhigh_desc
        ReasoningLevel.MAX -> R.string.reasoning_max_desc
    }
)
