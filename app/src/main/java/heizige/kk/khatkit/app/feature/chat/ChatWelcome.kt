package heizige.kk.khatkit.app.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.app.R
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.scroll.mochiVelocityBlur
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

/** Local draft actions only. Opening an empty chat never prepares or executes extensions. */
@Composable
internal fun ChatWelcomeHost(
    visible: Boolean,
    model: Model?,
    inputBarHeight: Dp,
    topInset: Dp,
    listState: LazyListState,
    onConnectModel: () -> Unit,
    onDraft: (String) -> Unit,
    onPickDocument: () -> Unit,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val documentDraft = stringResource(R.string.chat_welcome_document_draft)
    val imageDraft = stringResource(R.string.chat_welcome_image_draft)
    val writingDraft = stringResource(R.string.chat_welcome_writing_draft)
    MochiBlurVisibility(visible = visible, modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .mochiVelocityBlur(listState, enabled = !rememberKkReduceMotion()),
            contentPadding = PaddingValues(
                start = MochiListDefaults.RowPadding,
                end = MochiListDefaults.RowPadding,
                top = topInset + MochiListDefaults.HeaderGap,
                bottom = inputBarHeight + MochiListDefaults.RowPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            if (model == null) {
                item(key = "connect-model") {
                    MochiListSection(footer = stringResource(R.string.chat_welcome_model_required)) {
                        MochiListRow(
                            title = stringResource(R.string.chat_welcome_connect_model),
                            onClick = onConnectModel,
                            chevron = true,
                        )
                    }
                }
            }
            item(key = "draft-ideas") {
                MochiListSection(header = stringResource(R.string.chat_welcome_draft_ideas)) {
                    MochiListRow(
                        title = stringResource(R.string.chat_welcome_document),
                        onClick = { onDraft(documentDraft); onPickDocument() },
                    )
                    if (model != null && Modality.IMAGE in model.inputModalities) {
                        MochiListRow(
                            title = stringResource(R.string.chat_welcome_image),
                            onClick = { onDraft(imageDraft); onPickImage() },
                        )
                    } else {
                        MochiListRow(
                            title = stringResource(R.string.chat_welcome_image_configure),
                            subtitle = stringResource(R.string.chat_welcome_image_requirement),
                            onClick = onConnectModel,
                            chevron = true,
                        )
                    }
                    MochiListRow(
                        title = stringResource(R.string.chat_welcome_writing),
                        onClick = { onDraft(writingDraft) },
                    )
                }
            }
        }
    }
}
