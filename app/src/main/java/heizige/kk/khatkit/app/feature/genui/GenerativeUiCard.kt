package heizige.kk.khatkit.app.feature.genui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.components.richtext.ZoomableAsyncImage
import heizige.kk.khatkit.app.feature.genui.data.GenerativeUiResult
import heizige.kk.khatkit.app.feature.genui.data.generativeUiResult
import heizige.kk.khatkit.app.feature.genui.data.generativeJson
import heizige.kk.khatkit.app.feature.genui.data.toGenerativeValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import heizige.kk.khatkit.ui.UiSheetOptions
import heizige.kk.khatkit.uikit.LocalKhatKitPageBackground
import heizige.kk.khatkit.uikit.resolveUiColor
import heizige.kk.khatkit.uikit.LocalKhatKitPageInline
import heizige.kk.khatkit.uikit.NodeTreePage
import heizige.kk.khatkit.uikit.mochi.LocalKkContentSizeOwner
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDisclosure
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme

/** Only the owning, writable conversation installs this callback. Export/history are read-only. */
val LocalGenerativeUiAction = staticCompositionLocalOf<((String, String, Map<String, Any?>) -> Unit)?> { null }
val LocalGenerativeUiRetry = staticCompositionLocalOf<((String) -> Unit)?> { null }

internal val GenerativeUiValuesSaver = Saver<SnapshotStateMap<String, Any?>, String>(
    save = { values ->
        generativeJson(values.mapValues { (_, value) ->
            if (value is Number && !value.toDouble().isFinite()) value.toString() else value
        }).toString()
    },
    restore = { raw ->
        runCatching {
            mutableStateMapOf<String, Any?>().apply {
                putAll((Json.parseToJsonElement(raw) as JsonObject).mapValues { it.value.toGenerativeValue() })
            }
        }.getOrNull()
    },
)

@Composable
fun GenerativeUiCard(tool: UIMessagePart.Tool, loading: Boolean = false) {
    val result = remember(tool.output) { tool.generativeUiResult() }
    val onAction = LocalGenerativeUiAction.current
    val onRetry = LocalGenerativeUiRetry.current
    val ownsHeight = !LocalKkContentSizeOwner.current
    val reduceMotion = rememberKkReduceMotion()
    val toolCallId = tool.toolCallId
    val handleAction = remember(toolCallId, onAction) {
        { action: String, values: Map<String, Any?> ->
            onAction?.invoke(toolCallId, action, values)
            Unit
        }
    }
    val options = remember { UiSheetOptions(hideTopBar = true, hideBottomBar = true) }
    if (result !is GenerativeUiResult.Ready) {
        MochiListCard(animateHeight = ownsHeight && !reduceMotion) {
            when (result) {
                GenerativeUiResult.Pending -> MochiListRow(
                    title = stringResource(R.string.genui_title),
                    subtitle = stringResource(if (loading) R.string.genui_generating else R.string.genui_incomplete),
                    loading = loading,
                )
                is GenerativeUiResult.Failed -> {
                    var expanded by rememberSaveable(tool.toolCallId) { mutableStateOf(false) }
                    MochiListDisclosure(
                        title = stringResource(R.string.genui_title),
                        subtitle = stringResource(
                            if (result.code == "WASM_UNAVAILABLE") R.string.genui_runtime_unavailable else R.string.genui_invalid_spec,
                        ),
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(result.code, style = MochiTheme.textStyles.footnote)
                            if (result.diagnostic.isNotBlank()) {
                                Text(result.diagnostic, style = MochiTheme.textStyles.footnote)
                            }
                        }
                    }
                    if (onRetry != null && result.code != "WASM_UNAVAILABLE") {
                        Box(Modifier.padding(16.dp)) {
                            MochiButton(onClick = { onRetry(toolCallId) }) {
                                Text(stringResource(R.string.genui_retry))
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        return
    }
    val spec = result.spec
    val values = rememberSaveable(toolCallId, spec, saver = GenerativeUiValuesSaver) {
        mutableStateMapOf<String, Any?>().apply { putAll(spec.root.initialValues()) }
    }
    val resolveRoot = remember(spec) { { fields: Map<String, Any?> -> spec.bindings.resolve(spec.root, fields) } }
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
                    fieldValues = values,
                    resolveRoot = resolveRoot,
                )
            }
        }
    }
}
