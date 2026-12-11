package heizige.kk.khatkit.app.feature.explore
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.theme.MochiTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.ai.provider.BuiltInTools
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.app.core.data.ai.mcp.McpServerConfig
import heizige.kk.khatkit.app.core.data.ai.mcp.McpStatus
import heizige.kk.khatkit.app.core.data.ai.mcp.serverUrl
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.utility.check
import heizige.kk.khatkit.app.core.ui.icons.utility.code
import heizige.kk.khatkit.app.core.ui.icons.utility.deployedCode
import heizige.kk.khatkit.app.core.ui.icons.utility.dns
import heizige.kk.khatkit.app.core.ui.icons.files.downloadForOffline
import heizige.kk.khatkit.app.core.ui.icons.utility.deleteForever
import heizige.kk.khatkit.app.core.ui.icons.utility.extension
import heizige.kk.khatkit.app.core.ui.icons.settings.memory
import heizige.kk.khatkit.app.core.ui.icons.files.package2
import heizige.kk.khatkit.app.core.ui.icons.ai.psychology
import heizige.kk.khatkit.app.core.ui.icons.automation.schedule
import heizige.kk.khatkit.app.core.ui.icons.utility.school
import heizige.kk.khatkit.app.core.ui.icons.automation.timer
import heizige.kk.khatkit.app.core.ui.icons.utility.travelExplore
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.dependency.DependencyCacheEntry
import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.hub.HubCardMarketInfo
import heizige.kk.khatkit.hub.HubResourceEntry
import heizige.kk.khatkit.app.core.util.toolCategory
import heizige.kk.khatkit.app.core.util.toolDescription
import heizige.kk.khatkit.app.core.util.toolTitle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.theme.LocalContentColor
import heizige.kk.khatkit.app.feature.explore.data.McpCardStatus
import heizige.kk.khatkit.app.feature.explore.helper.mcpCardStatus
import heizige.kk.khatkit.app.feature.explore.helper.maskMcpUrl
import ui.feice.mochi.basic.MochiContextMenu
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.icons.MochiLucideIcon
import androidx.compose.ui.platform.LocalContext
import heizige.kk.khatkit.app.core.ui.components.ui.ItemContextPreview
import heizige.kk.khatkit.app.core.util.writeClipboardText
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion

/** 数字类信息（版本号、票数、体积、哈希）统一走等宽数字，避免上下行对不齐。 */
internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * 行首图标：照 iOS 26 设置行，28dp（[MochiListDefaults.LeadingSize]）连续圆角方块 + 12% 主色底，图标 17dp 主色。
 * 整组图标因此带一点色，但只有一种色相 —— 一排条目不会变成调色盘。
 * 内容类型就靠这一枚图标区分，行里不再写「技能合集」这类字样。
 */
@Composable
internal fun RowIcon(icon: ImageVector, tint: Color = MochiTheme.colorScheme.primary) {
    Box(
        modifier = Modifier
            .size(MochiListDefaults.LeadingSize)
            .clip(MochiTheme.shapes.small)
            .background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = tint,
        )
    }
}

/**
 * 行上的状态标签，放进 [MochiListRow] 的 status 槽。整页只有一个强调色：`accent = true` 才用主色，
 * 其余走中性面，模型能力、连接状态这一排不会出现多种饱和色。
 */
@Composable
internal fun StatusChip(text: String, accent: Boolean = false) {
    MochiListStatusChip(
        text = text,
        containerColor = if (accent) {
            MochiTheme.colorScheme.primary.copy(alpha = 0.15f)
        } else {
            MochiTheme.colorScheme.surfaceContainerHighest
        },
        contentColor = if (accent) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 行尾的圆形小动作（下载 / 配置 / 卸载 / 已装）：Mochi 图标按钮，比默认 48dp 收一档，
 * 让列表行保持 iOS 行高。图标色取按钮下发的内容色。
 */
@Composable
internal fun RowActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    style: MochiButtonStyle = MochiButtonStyle.Tonal,
) {
    MochiIconButton(onClick = onClick, enabled = enabled, style = style, size = 34.dp) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
            tint = LocalContentColor.current,
        )
    }
}

@Composable
internal fun ToolRow(
    tool: LocalToolInfo,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    MochiListRow(
        title = stringResource(tool.titleRes),
        subtitle = stringResource(tool.descRes),
        leading = { RowIcon(tool.icon()) },
        status = {
            if (enabled) {
                StatusChip(text = stringResource(R.string.explore_market_enabled), accent = true)
            } else {
                StatusChip(text = stringResource(R.string.explore_market_disabled))
            }
        },
        onClick = onClick,
    )
}

@Composable
internal fun SkillRow(
    name: String,
    description: String,
    onClick: () -> Unit,
) {
    MochiListRow(
        title = name,
        subtitle = description.takeIf { it.isNotBlank() },
        onClick = onClick,
        leading = { RowIcon(school) },
        chevron = true,
    )
}

@Composable
internal fun McpRow(
    server: McpServerConfig,
    status: McpStatus?,
    onClick: () -> Unit,
    onConfigure: (() -> Unit)? = null,
) {
    // 展示用 URL 一律过掩码：带 token 的 query 不能出现在列表上。
    val displayUrl = maskMcpUrl(server.serverUrl)
    val name = server.commonOptions.name.ifBlank { displayUrl }
    val cardStatus = mcpCardStatus(server, status)
    MochiListRow(
        title = name,
        subtitle = displayUrl,
        leading = { RowIcon(dns) },
        onClick = onClick,
        status = {
            when (cardStatus) {
                McpCardStatus.NEEDS_CONFIG -> StatusChip(stringResource(R.string.explore_market_mcp_needs_config))
                McpCardStatus.CONNECT_FAILED -> StatusChip(stringResource(R.string.explore_market_mcp_error))
                McpCardStatus.CONFIGURED -> when (status) {
                    McpStatus.Connected -> StatusChip(stringResource(R.string.explore_market_mcp_connected), accent = true)
                    McpStatus.Connecting, is McpStatus.Reconnecting -> StatusChip(stringResource(R.string.explore_market_mcp_connecting))
                    is McpStatus.Error -> StatusChip(stringResource(R.string.explore_market_mcp_error))
                    McpStatus.NeedsAuthorization, McpStatus.Authorizing -> StatusChip(stringResource(R.string.explore_market_mcp_needs_auth))
                    else -> StatusChip(
                        if (server.commonOptions.enable) {
                            stringResource(R.string.explore_market_mcp_disconnected)
                        } else {
                            stringResource(R.string.explore_market_mcp_stopped)
                        }
                    )
                }
            }
        },
        trailing = if (cardStatus == McpCardStatus.NEEDS_CONFIG && onConfigure != null) {
            {
                RowActionButton(
                    icon = heizige.kk.khatkit.app.core.ui.icons.settings.settings,
                    contentDescription = stringResource(R.string.explore_market_mcp_configure_named, name),
                    onClick = onConfigure,
                )
            }
        } else {
            null
        },
    )
}

/** 服务端给的图标语义名 -> 本机图标；认不出就退回该 kind 的默认图标。 */
@Composable
internal fun resourceIcon(name: String, kind: String): ImageVector = when (name) {
    "travel_explore", "travelExplore" -> travelExplore
    "psychology", "research", "science" -> psychology
    "dns", "server", "cloud" -> dns
    "extension", "puzzle" -> extension
    "bolt", "automation" -> bolt
    "package", "package2", "bundle" -> package2
    "code" -> code
    "schedule", "timer" -> schedule
    else -> when (kind) {
        HubResourceEntry.KIND_MCP -> dns
        HubResourceEntry.KIND_BUNDLE -> package2
        else -> school
    }
}

@Composable
internal fun resourceKindLabel(entry: HubResourceEntry): String = when {
    entry.isSkillPack -> stringResource(R.string.explore_market_section_skill_packs)
    entry.isMcp -> stringResource(R.string.explore_market_section_mcp_services)
    entry.isBundle -> stringResource(R.string.explore_market_section_bundles)
    else -> stringResource(R.string.explore_market_resource)
}

/** 行内元信息：条目数 + 下载量 + 体积，压成一行，避免窄行里堆一排胶囊。 */
@Composable
internal fun resourceMetaLine(entry: HubResourceEntry): String {
    val itemCountPart = if (entry.itemCount > 0) {
        stringResource(R.string.explore_market_resource_items_count, entry.itemCount)
    } else {
        null
    }
    val downloadsPart = if (entry.downloads > 0) downloadsLabel(entry.downloads) else null
    val sizePart = if (entry.sizeBytes > 0) formatBytes(entry.sizeBytes) else null
    return listOfNotNull(itemCountPart, downloadsPart, sizePart).joinToString(" · ")
}

/**
 * 资源市场的一行：图标块 + 名称 + 摘要 / 元信息两行 + 行尾圆形动作。
 * 点行进详情，圆形按钮直接下载；已装 / 安装中把动作位换成状态，免得同一个包给两次下载入口。
 */
@Composable
internal fun ResourceRow(
    entry: HubResourceEntry,
    installed: Boolean,
    busy: Boolean,
    onInstall: () -> Unit,
    onClick: () -> Unit,
    // P0-5：MCP 服务条目多一个「配置」入口；技能合集 / 合集包传 null 不显示。
    onConfigure: (() -> Unit)? = null,
    // P0-5：装过但缺必填的 MCP 条目，行上直接标「需要配置」。
    needsConfig: Boolean = false,
    // OCR2：已安装的原生插件条目显示大小与卸载入口（其它 kind 传 null，不显示）。
    sizeLabel: String? = null,
    onUninstall: (() -> Unit)? = null,
) {
    // 摘要与元信息各占一行（MochiListRow 的副标题最多两行），不再用「·」把两类信息拼成一串。
    val subtitle = listOfNotNull(
        entry.description.ifBlank { entry.items.take(3).joinToString(" · ") }.takeIf { it.isNotBlank() },
        resourceMetaLine(entry).takeIf { it.isNotBlank() },
    ).joinToString("\n").takeIf { it.isNotBlank() }
    MochiListRow(
        title = entry.name,
        subtitle = subtitle,
        leading = { RowIcon(resourceIcon(entry.icon, entry.kind)) },
        onClick = onClick,
        loading = busy,
        status = if (needsConfig) {
            { StatusChip(text = stringResource(R.string.explore_market_mcp_needs_config)) }
        } else {
            null
        },
        trailing = if (busy) {
            null
        } else {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (onConfigure != null) {
                        RowActionButton(
                            icon = heizige.kk.khatkit.app.core.ui.icons.settings.settings,
                            contentDescription = stringResource(R.string.explore_market_mcp_configure_named, entry.name),
                            onClick = onConfigure,
                        )
                    }
                    when {
                        installed && onUninstall != null -> RowActionButton(
                            icon = heizige.kk.khatkit.app.core.ui.icons.utility.delete,
                            contentDescription = stringResource(R.string.explore_market_uninstall),
                            onClick = { onUninstall() },
                        )
                        installed -> RowActionButton(
                            icon = check,
                            contentDescription = stringResource(R.string.explore_market_state_installed),
                            onClick = {},
                            enabled = false,
                        )
                        else -> RowActionButton(
                            icon = downloadForOffline,
                            contentDescription = stringResource(R.string.explore_market_cd_download_named, entry.name),
                            onClick = onInstall,
                            style = MochiButtonStyle.Filled,
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun ModelRow(
    providerName: String,
    model: Model,
    onClick: () -> Unit,
) {
    val badges = model.abilityBadges()
    MochiListRow(
        title = model.displayName.ifBlank { model.modelId },
        // 供应商一行、能力一行：能力标签之间是同一对象的并列属性，才用「·」连。
        subtitle = listOfNotNull(
            providerName.takeIf { it.isNotBlank() },
            badges.takeIf { it.isNotEmpty() }?.joinToString(" · "),
        ).joinToString("\n").takeIf { it.isNotBlank() },
        leading = { RowIcon(memory) },
        chevron = true,
        onClick = onClick,
    )
}

/** 能力标签只做文案，不再一人一种饱和色（配色一致性锁）。 */
@Composable
internal fun Model.abilityBadges(): List<String> {
    val badges = mutableListOf<String>()
    if (ModelAbility.TOOL in abilities) badges.add(stringResource(R.string.explore_market_badge_tool_call))
    if (ModelAbility.REASONING in abilities) badges.add(stringResource(R.string.explore_market_badge_reasoning))
    if (Modality.IMAGE in inputModalities) badges.add(stringResource(R.string.explore_market_badge_vision_input))
    if (Modality.IMAGE in outputModalities || type == ModelType.IMAGE) badges.add(stringResource(R.string.explore_market_badge_image_output))
    if (BuiltInTools.Search in tools) badges.add(stringResource(R.string.explore_market_badge_builtin_search))
    if (BuiltInTools.ImageGeneration in tools) badges.add(stringResource(R.string.explore_market_badge_image_generation))
    return badges.take(4)
}

@Composable
internal fun LocalCardRow(
    name: String,
    version: String,
    triggers: List<String>,
    onClick: () -> Unit,
) {
    MochiListRow(
        title = name,
        subtitle = stringResource(R.string.explore_market_local_card_meta, version),
        leading = { RowIcon(extension) },
        chevron = true,
        onClick = onClick,
        status = { StatusChip(text = triggers.joinToString("/").ifBlank { "local" }) },
    )
}

/**
 * 依赖包一行。
 *
 * [cached] 非空 = 本机已下载（报大小与 sha256，行尾可删）；为空 = 已安装卡片声明了但还没下载
 * （下载发生在运行卡片时，见 `dependency-system.md`），此时只报状态、不给删除入口。
 */
@Composable
internal fun DependencyRow(
    name: String,
    version: String,
    cached: DependencyCacheEntry?,
    onDelete: () -> Unit,
) {
    // 整行不可点：这一行只报「本机缓存了什么」，唯一的动作是行尾删除。
    MochiListRow(
        title = stringResource(R.string.explore_market_name_version, name, version),
        subtitle = if (cached != null) {
            formatBytes(cached.sizeBytes) + " · SHA-256 " + cached.sha256.take(12) + "…"
        } else {
            stringResource(R.string.explore_market_dependency_pending)
        },
        leading = { RowIcon(deployedCode) },
        trailing = if (cached != null) {
            {
                RowActionButton(
                    icon = deleteForever,
                    contentDescription = stringResource(R.string.explore_market_cd_delete_dependency),
                    onClick = onDelete,
                )
            }
        } else {
            null
        },
    )
}

/**
 * 扩展目录的一行：
 * 行首以符号图标表示分类，标题与简介优先使用本地化字段；行尾保留安装 / 更新 / 已装动作。
 *
 * 一级页的预览区与二级「卡片市场」全量列表共用这一行。
 */
@Composable
internal fun MarketCardRow(
    entry: CardIndexEntry,
    installedVersion: String?,
    triggers: List<String>,
    hubInfo: HubCardMarketInfo?,
    busy: Boolean,
    onClick: () -> Unit,
    // 行尾动作与技能 / MCP 行（[ResourceRow]）同一套：没装 = 下载，装了但不是最新 = 更新，
    // 已是最新 = 不可点的对勾。行内不再有「已安装」文字药丸，也不再给下一级箭头。
    onInstall: () -> Unit,
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 状态判定与轮播药丸同一套。
    val installState = installedVersion?.let { cardInstallState(it, entry.version) }
    val meta = cardMetaLine(entry = entry, triggers = triggers, hubInfo = hubInfo, stateLabel = null)
    val locales = rememberToolLocales()
    val context = LocalContext.current
    MochiContextMenu(
        modifier = modifier,
        enabled = !rememberKkReduceMotion(),
        shape = MochiTheme.shapes.extraLarge,
        items = listOf(
            MochiItem(stringResource(R.string.explore_market_detail_section_info), icon = { MochiLucideIcon("info", tint = it) }),
            MochiItem(stringResource(R.string.copy), icon = { MochiLucideIcon("copy", tint = it) }),
        ),
        onItemClick = { if (it == 0) onClick() else context.writeClipboardText(entry.name) },
        onPreviewClick = onClick,
        preview = {
            ItemContextPreview(
                title = entry.toolTitle(locales),
                subtitle = entry.toolDescription(locales).ifBlank { entry.summary },
                details = listOf(entry.name, entry.version, meta),
            )
        },
    ) {
        MochiListRow(
            // 本地化字段缺失时，标题与简介会回退到卡片名称 / 原始简介。
            title = entry.toolTitle(locales),
            // 简介与元信息各占一行，副标题最多两行。
            subtitle = listOf(entry.toolDescription(locales).ifBlank { entry.summary }, meta)
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .takeIf { it.isNotBlank() },
            leading = { MochiIonicon(entry.toolCategory().icon, tint = MochiTheme.colorScheme.primary) },
            leadingStyle = MochiListLeadingStyle.Symbol,
            onClick = onClick,
            loading = busy,
            trailing = if (busy) {
                null
            } else {
                {
                    when (installState) {
                        // 已安装是纯状态位：Tonal + `enabled = false` 拿掉点击与无障碍焦点。卸载入口在详情面板里。
                        CardInstallState.INSTALLED -> RowActionButton(
                            icon = check,
                            contentDescription = stringResource(R.string.explore_market_state_installed),
                            onClick = {},
                            enabled = false,
                        )
                        CardInstallState.UPDATE -> RowActionButton(
                            icon = downloadForOffline,
                            contentDescription = stringResource(R.string.explore_market_state_update),
                            onClick = onUpdate,
                            style = MochiButtonStyle.Filled,
                        )
                        else -> RowActionButton(
                            icon = downloadForOffline,
                            contentDescription = stringResource(R.string.explore_market_cd_download_named, entry.name),
                            onClick = onInstall,
                            style = MochiButtonStyle.Filled,
                        )
                    }
                }
            },
        )
    }
}
