package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.components.ui.SkeletonAsyncImage
import heizige.kk.khatkit.app.core.ui.icons.navigation.refresh
import heizige.kk.khatkit.app.feature.chat.data.WelcomeWidget
import heizige.kk.khatkit.app.feature.chat.helper.ChatWelcomeManager
import heizige.kk.khatkit.ui.CardWidgetLayout
import heizige.kk.khatkit.ui.WidgetFrame
import heizige.kk.khatkit.ui.localizedErrors
import heizige.kk.khatkit.uikit.Render
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.MochiHorizontalDivider
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiConcentricContainer
import ui.feice.mochi.theme.MochiTheme

/** 标题与内容共用 Mochi 行内边距，内层圆角由同一份内缩推导。 */
private val TilePadding: Dp = MochiListDefaults.RowPadding

/**
 * 按当前格数选择卡片提供的布局。
 * 各版本共用一份字段值，从小拖到大、再拖回来，输入不会丢。
 */
@Composable
internal fun WidgetTileContent(
    widget: WelcomeWidget,
    title: String,
    corner: Dp,
    readOnly: Boolean,
    manager: ChatWelcomeManager,
) {
    val context = LocalContext.current
    val name = widget.card.manifest.name
    val content = widget.content
    val values = remember(content) {
        mutableStateMapOf<String, Any?>().apply {
            content?.let { c ->
                (listOf(c.root) + c.layouts.map { it.root }).forEach { root ->
                    root.initialValues().forEach { (key, value) -> if (key !in this) this[key] = value }
                }
            }
        }
    }
    val errors = remember(content) { mutableStateMapOf<String, String>() }
    val layout = content?.pick(widget.size.width, widget.size.height)
    val body: @Composable () -> Unit = { WidgetBody(widget, layout, values, errors, readOnly, manager) }
    when (layout?.frame ?: WidgetFrame.HEADER) {
        WidgetFrame.HEADER -> WelcomeWidgetFrame(
            title = title,
            corner = corner,
            loading = widget.loading,
            onRefresh = {
                val root = layout?.root
                errors.clear()
                root?.localizedErrors(context, values)?.let(errors::putAll)
                if (errors.isEmpty()) manager.refreshFromHeader(name, root?.collect(values).orEmpty())
            },
            modifier = Modifier.fillMaxSize(),
            enabled = !readOnly,
            content = body,
        )
        WidgetFrame.PLAIN -> Box(Modifier.fillMaxSize().padding(TilePadding)) {
            MochiConcentricContainer(corner, TilePadding, body)
        }
        WidgetFrame.FULL -> Box(Modifier.fillMaxSize()) {
            MochiConcentricContainer(corner, 0.dp, body)
        }
    }
}

@Composable
private fun WidgetBody(
    widget: WelcomeWidget,
    layout: CardWidgetLayout?,
    values: MutableMap<String, Any?>,
    errors: MutableMap<String, String>,
    readOnly: Boolean,
    manager: ChatWelcomeManager,
) {
    val context = LocalContext.current
    val root = layout?.root
    if (root == null) {
        if (widget.loading) {
            KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 2, avatar = false, card = false)
            return
        }
        Text(
            stringResource(if (widget.failed) R.string.chat_widget_failed else R.string.chat_widget_empty),
            style = MochiTheme.textStyles.footnote,
            color = if (widget.failed) MochiTheme.colorScheme.error else MochiTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    root.Render(
        values = values,
        errors = errors,
        pickerHost = null,
        readOnly = readOnly,
        onAction = { action ->
            if (!readOnly) {
                errors.clear()
                errors.putAll(root.localizedErrors(context, values))
                if (errors.isEmpty()) manager.refresh(widget.card.manifest.name, action, root.collect(values))
            }
        },
        markdown = { text, modifier -> Box(modifier) { MarkdownBlock(text) } },
        image = { src, description, modifier ->
            SkeletonAsyncImage(
                model = when {
                    src.startsWith("content://") -> android.net.Uri.parse(src)
                    src.startsWith("https://") -> src
                    else -> java.io.File(src)
                },
                contentDescription = description,
                modifier = modifier,
            )
        },
    )
}

/** 紧凑小组件标题：给名称留出整行宽度，刷新按钮保留 44dp 触摸区域。 */
@Composable
internal fun WelcomeWidgetFrame(
    title: String,
    loading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    corner: Dp = MochiListDefaults.SectionCorner,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MochiListDefaults.RowMinHeight)
                .padding(horizontal = TilePadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = MochiTheme.textStyles.navTitle,
                minFontScale = 0.75f,
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            WelcomeRefreshButton(
                stringResource(R.string.chat_widget_refresh),
                refresh,
                loading,
                onRefresh,
                Modifier.size(44.dp),
                enabled = enabled,
            )
        }
        Column(Modifier.fillMaxWidth()) {
            MochiHorizontalDivider(Modifier.padding(horizontal = TilePadding))
            Box(
                Modifier.fillMaxWidth().padding(
                    start = TilePadding,
                    end = TilePadding,
                    top = MochiListDefaults.HeaderGap,
                    bottom = TilePadding,
                ),
            ) {
                MochiConcentricContainer(corner, TilePadding, content)
            }
        }
    }
}
