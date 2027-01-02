package heizige.kk.khatkit.app.feature.automation

import heizige.kk.khatkit.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.MochiMenuPopup
import heizige.kk.khatkit.uikit.mochi.MochiMenuRow
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiTrigger
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

private val ButtonSize = 48.dp

@Composable
internal fun ApprovalButtons(
    systemWindow: Boolean,
    active: Boolean,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onRemember: () -> Unit,
    oneShot: Boolean = false,
) {
    var expanded by remember(active) { mutableStateOf(false) }
    var answered by remember { mutableStateOf(false) }
    val enabled = active && !answered
    val allowOnce = stringResource(R.string.approval_allow_once)
    val allowTenMinutes = stringResource(R.string.approval_allow_ten_minutes)
    val moreOptions = stringResource(R.string.approval_more_options)
    val denyLabel = stringResource(R.string.approval_deny)
    val allowLabel = stringResource(R.string.approval_allow)
    fun answer(action: () -> Unit) {
        if (!active || answered) return
        answered = true
        expanded = false
        action()
    }
    val scheme = MochiTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        MochiIconButton(
            onClick = { answer(onDeny) }, enabled = enabled, size = ButtonSize,
            colors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal).copy(container = scheme.errorContainer, content = scheme.onErrorContainer),
            modifier = Modifier.approvalKeys(enabled, { answer(onDeny) }).semantics { contentDescription = denyLabel },
        ) { MochiIonicon("close", size = 20.dp) }

        if (oneShot) {
            MochiIconButton(
                onClick = { answer(onApprove) }, enabled = enabled, size = ButtonSize,
                colors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal).copy(container = scheme.primary, content = scheme.onPrimary),
                modifier = Modifier.approvalKeys(enabled, { answer(onApprove) }).semantics { contentDescription = allowOnce },
            ) { MochiIonicon("checkmark", size = 20.dp) }
        } else Box(contentAlignment = Alignment.Center) {
            // 两个宿主共用触发按钮。系统窗口只包住胶囊，菜单需另开 Popup 才能超出窗口。
            MochiIconDropdown(
                expanded = expanded && !systemWindow, onExpandedChange = { expanded = it && enabled },
                items = persistentListOf(MochiItem(allowOnce), MochiItem(allowTenMinutes)),
                onItemClick = { index ->
                    when (index) {
                        0 -> answer(onApprove)
                        1 -> answer(onRemember)
                    }
                },
                onClick = { answer(onApprove) }, enabled = enabled, size = ButtonSize,
                behavior = MochiDropdownDefaults.iconBehavior().copy(trigger = MochiTrigger.LongPress),
                colors = MochiDropdownDefaults.iconDropdownColors(scheme.primary, scheme.onPrimary),
                modifier = Modifier.approvalKeys(enabled, { answer(onApprove) }, { expanded = true }).semantics {
                    contentDescription = allowLabel
                    onClick(label = allowOnce, action = null)
                    onLongClick(label = moreOptions, action = null)
                },
            ) { MochiIonicon("checkmark", size = 20.dp) }
            if (systemWindow && active) {
                MochiMenuPopup(
                    expanded, { expanded = false }, modifier = Modifier.width(IntrinsicSize.Max),
                    containerColor = scheme.surfaceContainerHighest,
                ) {
                    MochiMenuRow(enabled = expanded, text = { Text(allowOnce) }, onClick = { answer(onApprove) })
                    MochiMenuRow(enabled = expanded, text = { Text(allowTenMinutes) }, onClick = { answer(onRemember) })
                }
            }
        }
    }
}

/** Mochi exposes semantics and pointer gestures; external keyboards need focus and key activation too. */
private fun Modifier.approvalKeys(enabled: Boolean, activate: () -> Unit, menu: (() -> Unit)? = null): Modifier =
    onPreviewKeyEvent { event ->
        if (!enabled) return@onPreviewKeyEvent false
        val action = when (event.key) {
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> activate
            Key.Menu -> menu
            else -> null
        } ?: return@onPreviewKeyEvent false
        if (event.type == KeyEventType.KeyUp) action()
        true
    }.focusable(enabled)
