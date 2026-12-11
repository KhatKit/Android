package heizige.kk.khatkit.app.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.app.R
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.scroll.mochiVelocityBlur
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/** Local draft actions only. Opening an empty chat never prepares or executes extensions. */
@Composable
internal fun ChatWelcomeHost(
    visible: Boolean,
    model: Model?,
    greetingName: String,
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
    val greeting = if (greetingName.isBlank()) stringResource(R.string.chat_welcome_greeting)
    else stringResource(R.string.chat_welcome_greeting_named, greetingName)
    val acceptsImages = model != null && Modality.IMAGE in model.inputModalities
    MochiBlurVisibility(visible = visible, modifier = modifier) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewport = (maxHeight - topInset - inputBarHeight -
                MochiListDefaults.RowPadding * 2).coerceAtLeast(0.dp)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
                    .mochiVelocityBlur(listState, enabled = !rememberKkReduceMotion()),
                contentPadding = PaddingValues(
                    top = topInset + MochiListDefaults.RowPadding,
                    bottom = inputBarHeight + MochiListDefaults.RowPadding,
                ),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                // One short welcome composition. Natural height may exceed the viewport for
                // large type / IME / landscape, in which case the existing scroller takes over.
                item(key = "welcome") {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = viewport),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .heightIn(min = (viewport - MochiButtonDefaults.Height -
                                    MochiListDefaults.SectionSpacing).coerceAtLeast(0.dp))
                                .padding(MochiListDefaults.RowPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(MochiListDefaults.HeaderGap),
                            ) {
                                MochiBlurText(
                                    text = greeting,
                                    modifier = Modifier.fillMaxWidth(),
                                    style = MochiTheme.textStyles.largeTitle.copy(textAlign = TextAlign.Center),
                                    color = MochiTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    minFontScale = 0.75f,
                                    overflow = TextOverflow.Ellipsis,
                                    contentAlignment = Alignment.Center,
                                )
                                MochiBlurText(
                                    text = stringResource(R.string.chat_welcome_subtitle),
                                    modifier = Modifier.fillMaxWidth(),
                                    style = MochiTheme.textStyles.subhead.copy(textAlign = TextAlign.Center),
                                    color = MochiTheme.colorScheme.onSurfaceVariant,
                                    contentAlignment = Alignment.Center,
                                )
                            }
                        }
                        MochiChipGroup {
                            if (model == null) {
                                MochiChip(
                                    label = stringResource(R.string.chat_welcome_connect_model),
                                    selected = false,
                                    onClick = onConnectModel,
                                    modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
                                    leadingIcon = { MochiIonicon("options", size = 17.dp) },
                                )
                            }
                            MochiChip(
                                label = stringResource(R.string.chat_welcome_document),
                                selected = false,
                                onClick = { onDraft(documentDraft); onPickDocument() },
                                modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
                                leadingIcon = { MochiIonicon("document-text", size = 17.dp) },
                            )
                            MochiChip(
                                label = stringResource(
                                    if (acceptsImages) R.string.chat_welcome_image
                                    else R.string.chat_welcome_image_configure
                                ),
                                selected = false,
                                onClick = {
                                    if (acceptsImages) { onDraft(imageDraft); onPickImage() }
                                    else onConnectModel()
                                },
                                modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
                                leadingIcon = { MochiIonicon("image", size = 17.dp) },
                            )
                            MochiChip(
                                label = stringResource(R.string.chat_welcome_writing),
                                selected = false,
                                onClick = { onDraft(writingDraft) },
                                modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
                                leadingIcon = { MochiIonicon("create", size = 17.dp) },
                            )
                        }
                    }
                }
            }
        }
    }
}
