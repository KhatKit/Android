package heizige.kk.khatkit.app.feature.genui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.components.richtext.ZoomableAsyncImage
import heizige.kk.khatkit.app.feature.genui.data.parseGenerativeUiSpec
import heizige.kk.khatkit.ui.UiSheetOptions
import heizige.kk.khatkit.uikit.LocalKhatKitPageBackground
import heizige.kk.khatkit.uikit.resolveUiColor
import heizige.kk.khatkit.uikit.LocalKhatKitPageInline
import heizige.kk.khatkit.uikit.NodeTreePage
import kotlinx.serialization.json.Json
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme

/** Only the owning, writable conversation installs this callback. Export/history are read-only. */
val LocalGenerativeUiAction = staticCompositionLocalOf<((String, String, Map<String, Any?>) -> Unit)?> { null }

@Composable
fun GenerativeUiCard(tool: UIMessagePart.Tool) {
    val spec = remember(tool.output) {
        runCatching {
            parseGenerativeUiSpec(Json.parseToJsonElement(tool.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }))
        }.getOrNull()
    }
    val onAction = LocalGenerativeUiAction.current
    val toolCallId = tool.toolCallId
    val handleAction = remember(toolCallId, onAction) {
        { action: String, values: Map<String, Any?> ->
            onAction?.invoke(toolCallId, action, values)
            Unit
        }
    }
    val options = remember { UiSheetOptions(hideTopBar = true, hideBottomBar = true) }
    if (spec == null) {
        MochiListSection {
            MochiListRow(
                title = stringResource(R.string.genui_title),
                subtitle = stringResource(R.string.genui_error),
            )
        }
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (spec.title.isNotBlank()) Text(spec.title, style = MochiTheme.textStyles.titleMedium)
        // Bound the existing page's lazy viewport inside the message's lazy list.
        // Long trees recycle rows instead of composing 512 nodes on every chat scroll.
        Box(
            Modifier.fillMaxWidth()
                .heightIn(max = 420.dp)
                .clip(MochiTheme.shapes.extraLarge),
        ) {
            CompositionLocalProvider(
                LocalKhatKitPageInline provides true,
                LocalKhatKitPageBackground provides (spec.backgroundColor?.let { resolveUiColor(it) } ?: Color.Unspecified),
            ) {
                NodeTreePage(
                    title = spec.title,
                    root = spec.root,
                    options = options,
                    readOnly = onAction == null,
                    onAction = handleAction,
                    onDismiss = {},
                    markdown = { text, modifier -> MarkdownBlock(content = text, modifier = modifier) },
                    image = { src, description, modifier ->
                        ZoomableAsyncImage(model = src, contentDescription = description, modifier = modifier)
                    },
                )
            }
        }
    }
}
