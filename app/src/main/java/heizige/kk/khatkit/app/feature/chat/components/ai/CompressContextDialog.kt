package heizige.kk.khatkit.app.feature.chat.components.ai

import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton

import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Job
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.OutlinedNumberInput
import heizige.kk.khatkit.uikit.mochi.KkSingleChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.SegmentedItem
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

@Composable
fun CompressContextDialog(
    onDismiss: () -> Unit,
    onConfirm: (additionalPrompt: String, targetTokens: Int, keepRecentMessages: Int) -> Job
) {
    var additionalPrompt by remember { mutableStateOf("") }
    var selectedTokens by remember { mutableIntStateOf(2000) }
    var keepRecentMessages by remember { mutableIntStateOf(32) }
    val tokenOptions = listOf(500, 1000, 2000, 4000)
    var currentJob by remember { mutableStateOf<Job?>(null) }
    // 「加载中点取消」只停任务、不关对话框（MochiDialog 点按钮后必调 onDismissRequest）
    var justCancelled by remember { mutableStateOf(false) }
    val isLoading = currentJob?.isActive == true

    // Monitor job completion
    LaunchedEffect(currentJob) {
        currentJob?.join()
        if (currentJob?.isCompleted == true && currentJob?.isCancelled == false) {
            onDismiss()
        }
        currentJob = null
    }

    // DG1：material3 AlertDialog → MochiDialog。压缩期间（isLoading）不关：点外面/返回都被拦下，
    // 任务结束后由上面的 LaunchedEffect 收口 onDismiss
    MochiDialog(
        visible = true,
        onDismissRequest = {
            if (justCancelled) {
                justCancelled = false
            } else if (currentJob?.isActive != true) {
                onDismiss()
            }
        },
        title = stringResource(R.string.chat_page_compress_context_title),
        actions = if (isLoading) {
            persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                    onClick = {
                        currentJob?.cancel()
                        currentJob = null
                        justCancelled = true
                    },
                ),
            )
        } else {
            persistentListOf(
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                ),
                MochiDialogAction(
                    label = stringResource(R.string.confirm),
                    role = MochiDialogActionRole.Primary,
                    onClick = {
                        currentJob = onConfirm(additionalPrompt, selectedTokens, keepRecentMessages)
                    },
                ),
            )
        },
        dismissOnOutsideTap = true,
    ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isLoading) {
                    Text(stringResource(R.string.chat_page_compressing))
                    KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 2, avatar = false)
                } else {
                    Text(stringResource(R.string.chat_page_compress_context_desc))

                    // Token size selector
                    Text(
                        text = stringResource(R.string.chat_page_compress_target_tokens),
                        style = MochiTheme.textStyles.subhead
                    )
                    KkSingleChoiceSegmentedRow(
                        modifier = Modifier.fillMaxWidth(),
                        items = tokenOptions.map { tokens ->
                            SegmentedItem(
                                label = "$tokens",
                                selected = selectedTokens == tokens,
                                onClick = { selectedTokens = tokens },
                            )
                        },
                    )

                    // Keep recent messages input
                    OutlinedNumberInput(
                        value = keepRecentMessages,
                        onValueChange = { keepRecentMessages = it },
                        label = stringResource(R.string.chat_page_compress_keep_recent),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Additional context input
                    Md3OutlinedTextFieldWithSlots(
                        value = additionalPrompt,
                        onValueChange = { additionalPrompt = it },
                        label = {
                            Text(stringResource(R.string.chat_page_compress_additional_prompt))
                        },
                        placeholder = {
                            Text(stringResource(R.string.chat_page_compress_additional_prompt_hint))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 4,
                        shape = MochiTheme.shapes.medium
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        MochiIonicon(
                            "warning-outline",
                            modifier = Modifier.size(20.dp),
                            tint = MochiTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(R.string.chat_page_compress_warning),
                            modifier = Modifier.weight(1f),
                            style = MochiTheme.textStyles.subhead,
                            color = MochiTheme.colorScheme.error,
                        )
                    }
                }
            }
    }
}
