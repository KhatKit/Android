package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.util.copyMessageToClipboard
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetState
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
fun ChatMessageCopySheet(sheetState: MochiSheetState, message: UIMessage, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    // U7b-6：直连 MochiSheet；"复制全部"放在 header 右侧（原来的 confirmText 槽）。
    val copyAll = {
        context.copyMessageToClipboard(message)
        sheetState.hide()
    }
    MochiSheet(state = sheetState, onDismiss = onDismissRequest) {
        KkSheetScaffold(
            header = {
                KkSheetHeader(
                    title = stringResource(R.string.select_and_copy),
                    actions = { MochiBarButton(stringResource(R.string.copy_all), onClick = copyAll, navId = "sheet.trailing") },
                )
            },
            onDismiss = { sheetState.hide() },
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Content
            val textParts = message.parts.filterIsInstance<UIMessagePart.Text>().filter { it.text.isNotBlank() }

            if (textParts.isEmpty()) {
                MochiListSection { MochiListRow(title = stringResource(R.string.no_text_content_to_copy)) }
            } else {
                SelectionContainer {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        textParts.fastForEach { textPart -> Text(text = textPart.text, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
    }
}
