package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.util.toMessageTimeString
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.toJavaLocalDateTime
import ui.feice.mochi.basic.MochiButtonColors
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * Only the message's action button participates in the long-press gesture. Mochi handles the
 * gesture in the Initial pass, so wrapping SelectionContainer would compete with text selection.
 * Its content is composed twice; the preview deliberately contains no message renderer, media
 * loader, tool forms, or other business effects.
 */
@Composable
internal fun ChatMessageContextMenu(
    message: UIMessage,
    previewText: String,
    items: ImmutableList<MochiItem>,
    colors: MochiButtonColors,
    onMore: () -> Unit,
) {
    MochiContextMenu(
        items = items,
        shape = MochiRoundedRectangle(22.dp),
        cornerRadius = 22.dp,
        preview = { ChatMessageContextPreview(message = message, text = previewText) },
    ) {
        MochiIconButton(
            onClick = onMore,
            style = MochiButtonStyle.Text,
            colors = colors,
            size = 44.dp,
        ) {
            MochiLucideIcon(
                name = "ellipsis",
                contentDescription = stringResource(R.string.chat_message_more_actions_description),
                size = 18.dp,
            )
        }
    }
}

@Composable
private fun ChatMessageContextPreview(message: UIMessage, text: String) {
    val excerpt = remember(text) { text.trim().take(1200) }
    val hasAttachments = remember(message.parts) {
        message.parts.any {
            it is UIMessagePart.Image || it is UIMessagePart.Video ||
                it is UIMessagePart.Audio || it is UIMessagePart.Document
        }
    }

    Column(
        modifier = Modifier
            .width(300.dp)
            .background(MochiDefaults.groupedContainer())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.chat_message_context_preview),
            style = MochiTheme.textStyles.footnote,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        if (excerpt.isNotEmpty()) {
            Text(
                text = excerpt,
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hasAttachments) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MochiLucideIcon(
                    name = "paperclip",
                    size = 16.dp,
                    tint = MochiTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.chat_input_attachment_section),
                    style = MochiTheme.textStyles.subhead,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = message.createdAt.toJavaLocalDateTime().toMessageTimeString(),
            style = MochiTheme.textStyles.footnote,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}
