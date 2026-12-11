package heizige.kk.khatkit.app.feature.explore
import ui.feice.mochi.theme.MochiTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.hub.HubResourceEntry
import heizige.kk.khatkit.uikit.mochi.kkBarButtonColors
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator as MochiActivityIndicator
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheetHeader

/**
 * 资源合集详情：Mochi 半屏面板，与卡片详情同一套骨架：
 * 面板头部（名称 + 关闭）→ 图标瓦片与「版本 / 类型」→ 标签 → 描述 → 「包含」分区 → 作者 → 安装 / 配置按钮。
 */
@Composable
internal fun ResourceDetailSheet(
    entry: HubResourceEntry,
    installed: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    /** P0-5：MCP 服务条目给「配置」入口；其它条目为 null。 */
    onConfigure: (() -> Unit)? = null,
    /** P0-5：已装但缺必填，详情里也标「需要配置」，与卡片/本机列表同一判定。 */
    needsConfig: Boolean = false,
) {
    val sheet = rememberMochiSheetState()
    LaunchedEffect(Unit) { sheet.show() }
    MochiSheet(state = sheet, onDismiss = onDismiss) {
        DetailSheetHeader(title = entry.name, onClose = { sheet.hide() })
        MochiSheetContent {
            DetailSheetHero(
                icon = resourceIcon(entry.icon, entry.kind),
                version = stringResource(R.string.explore_market_version_prefix, entry.version),
                kicker = resourceKindLabel(entry),
            )

            MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp), spacing = 6.dp) {
                if (installed) {
                    TagChip(
                        label = stringResource(R.string.explore_market_state_installed),
                        containerColor = MochiTheme.colorScheme.primaryContainer,
                        contentColor = MochiTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (needsConfig) {
                    TagChip(
                        label = stringResource(R.string.explore_market_mcp_needs_config),
                        containerColor = MochiTheme.colorScheme.tertiaryContainer,
                        contentColor = MochiTheme.colorScheme.onTertiaryContainer,
                    )
                }
                entry.tags.take(4).forEach { tag -> TagChip(label = tag) }
                val meta = resourceMetaLine(entry)
                if (meta.isNotBlank()) {
                    TagChip(label = meta)
                }
            }

            if (entry.description.isNotBlank()) {
                Text(
                    text = entry.description,
                    style = MochiTheme.textStyles.subhead,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (entry.items.isNotEmpty()) {
                MochiListSection(header = stringResource(R.string.explore_market_includes)) {
                    entry.items.forEach { item -> MochiListRow(title = item) }
                }
            }

            if (busy) DetailBusyRow()

            if (entry.author.isNotBlank()) {
                Text(
                    text = stringResource(R.string.explore_market_provided_by, entry.author),
                    style = MochiTheme.textStyles.footnote,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailPrimaryButton(
                    text = when {
                        busy -> stringResource(R.string.explore_market_action_installing)
                        installed -> stringResource(R.string.explore_market_action_reinstall)
                        else -> stringResource(R.string.explore_market_action_download_enable)
                    },
                    onClick = { if (!busy) onInstall() },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                )
                // P0-5：先配置再安装 —— 缺必填的 MCP 条目也能在这里进表单预填。
                if (onConfigure != null) {
                    DetailPrimaryButton(
                        text = stringResource(R.string.explore_market_mcp_configure),
                        onClick = { if (!busy) onConfigure() },
                        style = MochiButtonStyle.Tonal,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 详情面板头部：标题居中，右上角一枚关闭键（面板头部按钮与面板圆角同心）。 */
@Composable
internal fun DetailSheetHeader(title: String, onClose: () -> Unit) {
    MochiSheetHeader(
        title = title,
        actions = {
            MochiBarIconButton(onClick = onClose, colors = kkBarButtonColors()) {
                Icon(
                    imageVector = close,
                    contentDescription = stringResource(R.string.explore_market_cancel),
                    modifier = Modifier.size(20.dp),
                    tint = MochiTheme.colorScheme.onSurface,
                )
            }
        },
    )
}

/**
 * 详情面板正文首行：图标瓦片 + 两行说明。版本独占一行（主色、等宽数字），
 * 类型 / 引擎 · 权限在下一行 —— 两者不是同一类信息，不用「·」拼在一起。
 */
@Composable
internal fun DetailSheetHero(icon: ImageVector, version: String?, kicker: String?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(MochiTheme.shapes.medium)
                .background(MochiTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MochiTheme.colorScheme.primary,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!version.isNullOrBlank()) {
                Text(
                    text = version,
                    style = MochiTheme.textStyles.subhead.tabular(),
                    color = MochiTheme.colorScheme.primary,
                )
            }
            if (!kicker.isNullOrBlank()) {
                Text(
                    text = kicker,
                    style = MochiTheme.textStyles.footnote,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 详情面板里「处理中」的一行：Mochi 活动指示器 + 文案。 */
@Composable
internal fun DetailBusyRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MochiActivityIndicator(size = 16.dp)
        Text(
            text = stringResource(R.string.explore_market_processing),
            style = MochiTheme.textStyles.subhead,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 详情面板的主操作：整宽 Mochi 按钮。 */
@Composable
internal fun DetailPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    style: MochiButtonStyle = MochiButtonStyle.Filled,
) {
    MochiButton(onClick = onClick, modifier = modifier, enabled = enabled, style = style) {
        Text(
            text = text,
            style = MochiTheme.textStyles.body.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
