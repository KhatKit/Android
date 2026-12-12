package heizige.kk.khatkit.app.core.ui.components.ui

import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.uikit.mochi.KkCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import ui.feice.mochi.navigation.MochiTitleBar
import heizige.kk.khatkit.uikit.mochi.MochiExpandableOptionItem
import androidx.compose.material3.LocalContentColor
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.icons.ai.autoAwesome
import heizige.kk.khatkit.app.core.ui.icons.navigation.keyboardArrowDown
import heizige.kk.khatkit.app.core.ui.icons.navigation.keyboardArrowUp
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import heizige.kk.khatkit.app.core.ui.theme.listCardStyle
import heizige.kk.khatkit.uikit.mochi.kkAnimateContentSize

/**
 * 以时间线/步骤卡片的形式展示一组思考过程。
 *
 * 适用于承载推理步骤、工具调用步骤，或两者混合的链式内容。组件支持：
 * - 在步骤较多时自动折叠，仅展示最后若干步
 * - 点击顶部控制条展开/收起全部步骤
 * - 通过 [collapsedAdaptiveWidth] 控制折叠态是否保持自适应宽度
 *
 * @param modifier 外层卡片的修饰符
 * @param cardColors 卡片配色
 * @param steps 需要渲染的步骤数据列表
 * @param collapsedVisibleCount 折叠时保留可见的尾部步骤数
 * @param collapsedAdaptiveWidth 是否在折叠态下使用内容自适应宽度
 * @param showTimeline 是否保留左侧 24dp 时间线槽与卡片内边距。
 *   `true`（默认）是「思考链」形态：卡片底 + 时间线 + 缩进；
 *   `false` 用于**纯工具调用块**——去掉时间线槽与内边距，让 `OptionItemStep`
 *   直接铺满消息宽度（配合透明 `cardColors` 可完全去掉背景层）。
 * @param content 每个步骤的具体 UI，由 [ChainOfThoughtScope] 提供步骤构建能力
 */
@Composable
fun <T> ChainOfThought(
    modifier: Modifier = Modifier,
    cardColors: CardColors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ),
    steps: List<T>,
    collapsedVisibleCount: Int = 2,
    collapsedAdaptiveWidth: Boolean = false,
    showTimeline: Boolean = true,
    /** 选项行自己的底块颜色；放在共享卡片里时传 `Color.Transparent`，透出 [cardColors] 那一层。 */
    optionRowBackground: Color = Color.Unspecified,
    /** 行与行之间画 Mochi 分组卡那种 0.5dp 分隔线（从文字起点开始）。 */
    showRowDivider: Boolean = false,
    /**
     * 展开内容的边距。默认左右 16dp（与标题行同宽）；
     * 聊天页在「整条消息一张卡」的形态里传四周 12dp，让展开内容保持等距内缩。
     */
    expandedContentPadding: PaddingValues = ExpandedContentPadding,
    /** Only counts content in currently composed steps, including reasoning previews. */
    onContentVisibilityChange: (Boolean) -> Unit = {},
    content: @Composable ChainOfThoughtScope.(T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val visibleContent = remember { mutableStateMapOf<Any, Boolean>() }
    val hasVisibleContent = visibleContent.values.any { it }
    val visibilityCallback by rememberUpdatedState(onContentVisibilityChange)
    SideEffect { onContentVisibilityChange(hasVisibleContent) }
    DisposableEffect(Unit) {
        onDispose { visibilityCallback(false) }
    }
    // 已经被外层消息卡包住时（行底块透明），这里不再自造另一套圆角：
    // 内层容器直接跟随外层消息卡的大圆角（26dp），把它里面所有行/折叠条的底色都裁成同一个弧。
    val sharedCard = optionRowBackground == Color.Transparent
    val canCollapse = steps.size > collapsedVisibleCount
    val shouldFillCollapseControlWidth = expanded || !collapsedAdaptiveWidth

    KkCard(
        modifier = modifier,
        color = cardColors.containerColor,
        contentColor = cardColors.contentColor,
        shape = if (sharedCard) {
            ui.feice.mochi.shape.MochiRoundedRectangle(ui.feice.mochi.list.MochiListDefaults.SectionCorner)
        } else {
            ui.feice.mochi.theme.MochiTheme.shapes.large
        },
        // KkCard 默认 contentPadding/insideMargin = 16dp，链式形态靠它 + 下面
        // 的 12dp 缩进凑出 28dp 左边距；无时间线形态必须归零，否则 item 铺不满宽度。
        contentPadding = if (showTimeline) PaddingValues(8.dp) else PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier
                // 上下不留内边距；横向只在保留时间线时留 8dp
                .padding(
                    if (showTimeline) {
                        PaddingValues(horizontal = 8.dp)
                    } else {
                        PaddingValues(0.dp)
                    }
                )
                .kkAnimateContentSize(),
        ) {
            val visibleSteps = if (expanded || !canCollapse) {
                steps
            } else {
                steps.takeLast(collapsedVisibleCount)
            }

            val lineColor = MaterialTheme.colorScheme.outlineVariant
            // 折叠控制条：和「思考 / 调用工具」同一套行皮（圆角底块 + 左图标 + 标题）
            if (canCollapse) {
                MochiOptionItem(
                    onClick = { expanded = !expanded },
                    contentPadding = ThinkingRowPadding,
                    modifier = if (shouldFillCollapseControlWidth) Modifier.fillMaxWidth() else Modifier,
                    shape = if (sharedCard) {
                        MochiTheme.shapes.large
                    } else {
                        MaterialTheme.shapes.small
                    },
                    backgroundColor = if (sharedCard) Color.Transparent else Color.Unspecified,
                    leadingContent = {
                        // 步数图标（Material Symbols format_list_numbered），和思考行的灯泡同一套尺寸/透明度
                        Icon(
                            imageVector = heizige.kk.khatkit.app.core.ui.icons.settings.formatListNumbered,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = LocalContentColor.current.copy(alpha = 0.7f),
                        )
                    },
                    trailingContent = {
                        // 右侧展开指示：收起 ›、展开翻转 90° 朝下，和 Mochi 列表的展开手感一致
                        val chevronRotation = androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (expanded) 90f else 0f,
                            animationSpec = ui.feice.mochi.anim.MochiMotions.responseSpring(0.3f, 0.6f),
                            label = "collapse_chevron",
                        ).value
                        Box(Modifier.graphicsLayer { rotationZ = chevronRotation }) {
                            heizige.kk.khatkit.uikit.mochi.KkChevron()
                        }
                    },
                    titleContent = {
                        // 文案「再显示 N 步 / 收起」切换走 Mochi 的模糊交叉淡化
                        ui.feice.mochi.effect.content.MochiBlurText(
                            text = if (expanded) {
                                stringResource(R.string.chain_of_thought_collapse)
                            } else {
                                stringResource(
                                    R.string.chain_of_thought_show_more_steps,
                                    steps.size - collapsedVisibleCount
                                )
                            },
                            style = MaterialTheme.typography.titleMedium,
                            // 折叠条自己就是展开开关：展开时标题也用主色
                            color = if (expanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                        )
                    },
                )
                // 折叠条与下面第一行之间也要有一条分隔线（样式和步骤间的一致）
                if (showRowDivider) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 48.dp, end = 16.dp)
                            .height(0.5.dp)
                            .background(lineColor.copy(alpha = 0.6f))
                    )
                }
            }

            // 每个步骤只绘制自己的连线分段并在节点处留空，
            // 避免使用离屏合成 + BlendMode.Clear（离屏层过大时部分设备会退化，节点区域被清成黑块）。
            val cards = listCardStyle()
            // 行间距取风格自带的 gap（MD3 默认 2dp，Miuix 0dp = 完全贴合）：
            // MD3 的分段卡片组本来就有这道 2dp 的轻微间隔，链上不该把它抹成 0。
            Column(verticalArrangement = Arrangement.spacedBy(if (showRowDivider) 0.dp else cards.gap)) {
                visibleSteps.fastForEachIndexed { index, step ->
                    val isFirst = index == 0
                    val isLast = index == visibleSteps.lastIndex
                    // 底块行的位号与行距：同一 ThinkingBlock 的选项行（推理 / 工具调用）
                    // 拼成**一块**分段卡 —— 圆角取 ListCardStyle.indexedShape（首行上圆角 /
                    // 末行下圆角为大圆角，中间行小圆角），行间距离取 ListCardStyle.gap
                    // （MD3 默认 2dp = 分段卡片组固有的轻微间隔；Miuix 0dp = 完全贴合），
                    // 整块的上下各留 4dp 呼吸（原来每行 4dp、行间 8dp 的缝就是这么来的）。
                    // 单步链 = indexedShape(0, 1) = 四角大圆角 + 上下各 4dp，与改动前逐值相同。
                    // 裸行（ask_user 那类）走 ChainOfThoughtStepContent，不用这两个值。
                    // 行自己带底色，所以也要圆角：共享卡里统一 16dp（大卡 26dp，行 16dp 一档收进去），
                    // 独立使用时仍按 ListCardStyle 的分段圆角。
                    val optionRowShape = if (sharedCard) {
                        MochiTheme.shapes.large
                    } else {
                        cards.indexedShape(index = index, count = visibleSteps.size)
                    }
                    // 行上下不再留 2dp：卡片的上下边距完全由 KkCard 自己决定
                    val optionRowPadding = PaddingValues(0.dp)
                    val scope = remember(
                        isFirst, isLast, lineColor, showTimeline, optionRowShape, optionRowPadding, optionRowBackground,
                        expandedContentPadding,
                    ) {
                        ChainOfThoughtScopeImpl(
                            isFirst = isFirst,
                            isLast = isLast,
                            lineColor = lineColor,
                            showTimeline = showTimeline,
                            optionRowShape = optionRowShape,
                            optionRowPadding = optionRowPadding,
                            optionRowBackground = optionRowBackground,
                            expandedContentPadding = expandedContentPadding,
                            visibleContent = visibleContent,
                        )
                    }
                    scope.content(step)
                    if (showRowDivider && !isLast) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 48.dp, end = 16.dp)
                                .height(0.5.dp)
                                .background(lineColor.copy(alpha = 0.6f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * [ChainOfThought] 内部使用的步骤渲染作用域。
 *
 * 通过该作用域可以声明单个步骤的图标、标题、附加信息以及可展开内容，
 * 并复用统一的时间线布局与交互行为。
 */
interface ChainOfThoughtScope {
    /**
     * 声明一个非受控步骤，由组件内部管理展开/折叠状态。
     *
     * @param icon 步骤图标
     * @param label 步骤标题区域
     * @param extra 标题右侧的附加信息
     * @param onClick 自定义点击行为；设置后优先于展开/折叠逻辑
     * @param collapsedAdaptiveWidth 是否在折叠且内容隐藏时使用自适应宽度
     * @param content 步骤展开后显示的内容；为 `null` 时步骤不可展开
     */
    @Composable
    fun ChainOfThoughtStep(
        icon: (@Composable () -> Unit)? = null,
        label: (@Composable () -> Unit),
        extra: (@Composable () -> Unit)? = null,
        onClick: (() -> Unit)? = null,
        collapsedAdaptiveWidth: Boolean = false,
        content: (@Composable () -> Unit)? = null,
    )

    /**
     * 声明一个受控步骤，由外部传入展开状态。
     *
     * 适合需要与外部状态联动的场景，例如“推理中预览 / 完成后收起”。
     *
     * @param expanded 当前是否处于展开状态
     * @param onExpandedChange 展开状态变化回调
     * @param icon 步骤图标
     * @param label 步骤标题区域
     * @param extra 标题右侧的附加信息
     * @param onClick 自定义点击行为；设置后优先于展开/折叠逻辑
     * @param collapsedAdaptiveWidth 是否在折叠且内容隐藏时使用自适应宽度
     * @param contentVisible 是否展示内容区域，可与 [expanded] 解耦
     * @param content 步骤内容；为 `null` 时步骤不可展开
     */
    @Composable
    fun ControlledChainOfThoughtStep(
        expanded: Boolean,
        onExpandedChange: (Boolean) -> Unit,
        icon: (@Composable () -> Unit)? = null,
        label: (@Composable () -> Unit),
        extra: (@Composable () -> Unit)? = null,
        onClick: (() -> Unit)? = null,
        collapsedAdaptiveWidth: Boolean = false,
        contentVisible: Boolean = expanded,
        content: (@Composable () -> Unit)? = null,
    )

    /**
     * 声明一个**选项行（OptionItem）样式**的步骤：行的皮换成
     * [MochiOptionItem] 的圆角底块（左图标 + 标题 + 尾部，16dp 内边距、minHeight 56dp），
     * 有内容可展开时再叠 [MochiExpandableOptionItem] 的「点击整行切换 + 尾部旋转箭头 +
     * 展开内容」。时间线、展开/折叠交互与普通步骤完全一致。
     *
     * **整链一块**：同一个 [ChainOfThought] 里的选项行按位号取
     * `ListCardStyle.indexedShape(位号, 步骤数)` —— 首行只保上圆角、末行只保下圆角、
     * 中间行小圆角，行间不留缝，整条链读起来是一张分段卡；单步链退化成四角大圆角。
     * 圆角数值全部来自 [heizige.kk.khatkit.app.core.ui.theme.ListCardStyle]
     * （`largeCorner` / `smallCorner`），本文件不新造数值。
     *
     * ⚠️ 位号按**整条链**计，不按「连续段」计：`ChainOfThought` 只拿到 `List<T>`，
     * 容器无法通用地问出每一步是选项行还是裸行（唯一混排的宿主是聊天页，`ask_user`
     * 工具走裸行）。裸行自带 8dp 行距、形状也完全不同，链本来就在那里断开，
     * 所以这里不为它再切一段位号。
     */
    @Composable
    fun OptionItemStep(
        icon: (@Composable () -> Unit)? = null,
        label: (@Composable () -> Unit),
        extra: (@Composable () -> Unit)? = null,
        onClick: (() -> Unit)? = null,
        content: (@Composable () -> Unit)? = null,
    )

    /** [OptionItemStep] 的受控版本，语义与 [ControlledChainOfThoughtStep] 一致。 */
    @Composable
    fun ControlledOptionItemStep(
        expanded: Boolean,
        onExpandedChange: (Boolean) -> Unit,
        icon: (@Composable () -> Unit)? = null,
        label: (@Composable () -> Unit),
        extra: (@Composable () -> Unit)? = null,
        onClick: (() -> Unit)? = null,
        contentVisible: Boolean = expanded,
        content: (@Composable () -> Unit)? = null,
        /**
         * 展开内容是否与标题行合成同一张卡（透传给
         * [MochiExpandableOptionItem] 的 `wrapContent`）。默认 `false` = 现状：
         * 内容渲染在底块下方。聊天页推理行传 `true`，工具行保持默认。
         */
        wrapContent: Boolean = false,
    )
}

/** 展开内容统一边距：左右 16dp、上 4dp、下 8dp（思考正文与询问表单共用同一份）。 */
internal val ExpandedContentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
private val ThinkingRowPadding = PaddingValues(ui.feice.mochi.list.MochiListDefaults.TextRowPadding)

/** 选项行标题是否处于「已展开」高亮态：只给标题文字用，图标/副文本不吃。 */
internal val LocalChainTitleHighlight = androidx.compose.runtime.staticCompositionLocalOf { false }

private class ChainOfThoughtScopeImpl(
    private val isFirst: Boolean,
    private val isLast: Boolean,
    private val lineColor: Color,
    /** 是否保留 24dp 时间线槽与连线；纯工具调用块为 false（见 [ChainOfThought.showTimeline]） */
    private val showTimeline: Boolean = true,
    /** 本行在整块里的圆角：`ListCardStyle.indexedShape(位号, 总数)`，见 [ChainOfThought] 的循环 */
    private val optionRowShape: Shape,
    /** 本行的纵向行距：块内 0dp 贴合，块的上下各留 4dp */
    private val optionRowPadding: PaddingValues,
    /** 选项行底块颜色；透明 = 透出外层共享卡片的底色 */
    private val optionRowBackground: Color = Color.Unspecified,
    /** 展开内容边距，见 [ChainOfThought.expandedContentPadding] */
    private val expandedContentPadding: PaddingValues = ExpandedContentPadding,
    private val visibleContent: SnapshotStateMap<Any, Boolean>,
) : ChainOfThoughtScope {
    @Composable
    private fun TrackContentVisibility(visible: Boolean) {
        val id = remember { Any() }
        SideEffect { visibleContent[id] = visible }
        DisposableEffect(Unit) {
            onDispose { visibleContent.remove(id) }
        }
    }

    @Composable
    override fun ChainOfThoughtStep(
        icon: @Composable (() -> Unit)?,
        label: @Composable (() -> Unit),
        extra: @Composable (() -> Unit)?,
        onClick: (() -> Unit)?,
        collapsedAdaptiveWidth: Boolean,
        content: @Composable (() -> Unit)?
    ) {
        var expanded by remember { mutableStateOf(false) }
        ChainOfThoughtStepContent(
            icon = icon,
            label = label,
            extra = extra,
            onClick = onClick,
            collapsedAdaptiveWidth = collapsedAdaptiveWidth,
            expanded = expanded,
            onExpandedChange = { expanded = it },
            contentVisible = expanded,
            content = content,
        )
    }

    @Composable
    override fun ControlledChainOfThoughtStep(
        expanded: Boolean,
        onExpandedChange: (Boolean) -> Unit,
        icon: @Composable (() -> Unit)?,
        label: @Composable (() -> Unit),
        extra: @Composable (() -> Unit)?,
        onClick: (() -> Unit)?,
        collapsedAdaptiveWidth: Boolean,
        contentVisible: Boolean,
        content: @Composable (() -> Unit)?
    ) {
        ChainOfThoughtStepContent(
            icon = icon,
            label = label,
            extra = extra,
            onClick = onClick,
            collapsedAdaptiveWidth = collapsedAdaptiveWidth,
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            contentVisible = contentVisible,
            content = content,
        )
    }

    @Composable
    override fun OptionItemStep(
        icon: @Composable (() -> Unit)?,
        label: @Composable () -> Unit,
        extra: @Composable (() -> Unit)?,
        onClick: (() -> Unit)?,
        content: @Composable (() -> Unit)?
    ) {
        var expanded by remember { mutableStateOf(false) }
        OptionItemStepContent(
            icon = icon,
            label = label,
            extra = extra,
            onClick = onClick,
            expanded = expanded,
            onExpandedChange = { expanded = it },
            contentVisible = expanded,
            content = content,
            optionRowShape = optionRowShape,
            optionRowPadding = optionRowPadding,
            rowBackground = optionRowBackground,
            wrapContent = false,
        )
    }

    @Composable
    override fun ControlledOptionItemStep(
        expanded: Boolean,
        onExpandedChange: (Boolean) -> Unit,
        icon: @Composable (() -> Unit)?,
        label: @Composable () -> Unit,
        extra: @Composable (() -> Unit)?,
        onClick: (() -> Unit)?,
        contentVisible: Boolean,
        content: @Composable (() -> Unit)?,
        wrapContent: Boolean,
    ) {
        OptionItemStepContent(
            icon = icon,
            label = label,
            extra = extra,
            onClick = onClick,
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            contentVisible = contentVisible,
            content = content,
            optionRowShape = optionRowShape,
            optionRowPadding = optionRowPadding,
            rowBackground = optionRowBackground,
            wrapContent = wrapContent,
        )
    }

    /**
     * 时间线的一段竖线：节点（20dp）上下各留 10dp 空隙，其余在 x = 12dp 处画 1dp 线。
     *
     * 只给**普通步骤**（槽里有圆点）用；选项行走 [optionItemTimelineLine]，但两条路径的
     * 竖线位置与粗细必须一致（x = 12dp、1dp），否则同一张卡片里的线会错开。
     */
    private fun Modifier.timelineLine(): Modifier = drawBehind {
        val x = 12.dp.toPx()
        val centerY = size.height / 2
        val gap = 10.dp.toPx()
        val strokeWidth = 1.dp.toPx()
        if (!isFirst) {
            drawLine(
                color = lineColor,
                start = Offset(x, 0f),
                end = Offset(x, centerY - gap),
                strokeWidth = strokeWidth,
            )
        }
        if (!isLast) {
            drawLine(
                color = lineColor,
                start = Offset(x, centerY + gap),
                end = Offset(x, size.height),
                strokeWidth = strokeWidth,
            )
        }
    }

    /**
     * 选项行专用的时间线：与 [timelineLine] 同一位置（x = 12dp）、同一粗细，但**不留断口**。
     *
     * [timelineLine] 会在节点高度的一半处留 20dp 给圆点；选项行的槽里**没有**圆点
     * （图标搬进了底块），而且展开内容是这一块的一部分，竖线得跟着长高 —— 按 [timelineLine]
     * 那种「取整块中心」的画法，展开后断口会跟着中心跑到展开内容里去。所以这里直接画满
     * 整个步骤高度，只有上下都没有邻居的单步不画。
     *
     * 首/末块各让开外层的 4dp 竖直内边距，免得竖线从卡片内边距里探出来。
     */
    private fun Modifier.optionItemTimelineLine(): Modifier = drawBehind {
        if (isFirst && isLast) return@drawBehind
        val inset = 4.dp.toPx()
        val x = 12.dp.toPx()
        drawLine(
            color = lineColor,
            start = Offset(x, if (isFirst) inset else 0f),
            end = Offset(x, if (isLast) size.height - inset else size.height),
            strokeWidth = 1.dp.toPx(),
        )
    }

    /**
     * 选项行（[MochiExpandableOptionItem]）版步骤的渲染。
     *
     * 与 [ChainOfThoughtStepContent] 的两点差异，都是「块」形态逼出来的：
     * 1. 左侧仍留 24dp 的**空**时间线槽（图标搬进底块的 leadingContent），
     *    竖线因此不会被底块盖住 —— 工具调用仍与上下步骤连在同一条链上；
     * 2. 底块恒 `fillMaxWidth`：OptionItem 是整行块，不参与折叠态的自适应宽度
     *    （[ChainOfThought] 的 `shouldFillCollapseControlWidth` 只看控制条）。
     *
     * 展开内容由 [MochiExpandableOptionItem] 在底块下方渲染，缩进与时间线继续由本文件
     * 负责：内容起点与底块左边缘对齐（32dp 那截已经由外面的空槽 + 8dp 间距占掉了），
     * 竖线则靠上面那条连续画法一路盖过内容区。行距与圆角由 [ChainOfThought] 按位号发下来
     * （[optionRowPadding] / [optionRowShape]），[wrapContent] 时内容改成落进同一张卡。
     */
    @Composable
    private fun OptionItemStepContent(
        icon: @Composable (() -> Unit)?,
        label: @Composable () -> Unit,
        extra: @Composable (() -> Unit)?,
        onClick: (() -> Unit)?,
        expanded: Boolean,
        onExpandedChange: (Boolean) -> Unit,
        contentVisible: Boolean,
        content: @Composable (() -> Unit)?,
        /** 本行在整块里的圆角，见 [ChainOfThought] 的 `cards.indexedShape(...)` */
        optionRowShape: Shape,
        /** 本行的纵向行距：块内 0dp 贴合，块的上下各留 4dp */
        optionRowPadding: PaddingValues,
        /** 展开内容是否与标题行合成同一张卡；只有推理行开 */
        wrapContent: Boolean,
        /** 底块颜色：共享卡片里传透明，让整条链透出同一层背景 */
        rowBackground: Color = Color.Unspecified,
    ) {
        TrackContentVisibility(contentVisible && content != null)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showTimeline) Modifier.optionItemTimelineLine() else Modifier)
                .padding(optionRowPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showTimeline) {
                // 空槽：只为让上面那条竖线有地方画（槽宽与普通步骤的图标槽一致）。
                Box(modifier = Modifier.width(24.dp))
            }

            // 标题行四周共用 16dp；折叠控制条与首个思考项遵循同一规则。
            val rowPadding = ThinkingRowPadding
            // 只有「能展开且已展开」的行，标题才用主色（图标和其它文字不受影响）
            val titleHighlighted = content != null && contentVisible
            androidx.compose.runtime.CompositionLocalProvider(
                LocalChainTitleHighlight provides titleHighlighted
            ) {
            if (content == null) {
                // 没有展开内容 = 没有可展开性，尾部也就不该有箭头（箭头由组件按内容决定）。
                MochiOptionItem(
                    onClick = onClick,
                    modifier = Modifier.weight(1f),
                    shape = optionRowShape,
                    backgroundColor = rowBackground,
                    contentPadding = rowPadding,
                    leadingContent = icon,
                    titleContent = label,
                    trailingContent = extra,
                )
            } else {
                MochiExpandableOptionItem(
                    expanded = expanded,
                    onExpandedChange = onExpandedChange,
                    onClick = onClick,
                    modifier = Modifier.weight(1f),
                    shape = optionRowShape,
                    // 推理行开「同卡」：展开内容落在这块之内，而不是块外的第二张卡。
                    // 工具行沿用默认（false），观感一字不变。
                    wrapContent = wrapContent,
                    backgroundColor = rowBackground,
                    leadingContent = icon,
                    titleContent = label,
                    trailingContent = extra,
                    contentVisible = contentVisible,
                    rowContentPadding = rowPadding,
                    // 可展开内容的边距：默认思考正文 / 工具结果 / 询问表单共用一套；
                    // 聊天页「整条一张卡」时传四周 12dp
                    contentPadding = expandedContentPadding,
                    expandedContent = content,
                )
            }
            }
        }
    }

    @Composable
    private fun ChainOfThoughtStepContent(
        icon: @Composable (() -> Unit)?,
        label: @Composable (() -> Unit),
        extra: @Composable (() -> Unit)?,
        onClick: (() -> Unit)?,
        collapsedAdaptiveWidth: Boolean,
        expanded: Boolean,
        onExpandedChange: (Boolean) -> Unit,
        contentVisible: Boolean,
        content: @Composable (() -> Unit)?
    ) {
        val hasContent = content != null
        TrackContentVisibility(contentVisible && hasContent)
        val shouldFillMaxWidth = !collapsedAdaptiveWidth || contentVisible

        Column(
            modifier = Modifier.then(
                if (shouldFillMaxWidth) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier
                }
            ),
        ) {
            // Label 行：Icon + Label + Extra + 指示器
            Row(
                modifier = Modifier
                    .then(if (showTimeline) Modifier.timelineLine() else Modifier)
                    .then(
                        if (shouldFillMaxWidth) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (onClick != null) {
                            Modifier
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onClick() }
                        } else if (hasContent) {
                            Modifier
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onExpandedChange(!expanded) }
                        } else {
                            Modifier
                        }
                    )
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 无时间线时不留 24dp 空槽，图标本身占位（图标仍要显示，见 ask_user 步骤）
                Box(
                    modifier = if (showTimeline) Modifier.width(24.dp) else Modifier.size(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.size(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (icon != null) {
                            Box(
                                modifier = Modifier.size(14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                icon()
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                        }
                    }
                }

                // Label
                Box(
                    modifier = Modifier.then(
                        if (shouldFillMaxWidth) {
                            Modifier.weight(1f)
                        } else {
                            Modifier
                        }
                    )
                ) {
                    label()
                }

                // Extra
                if (extra != null) {
                    extra()
                }

                // 指示器：有展开内容时显示展开/折叠箭头（onClick 不再额外画向右箭头）
                if (hasContent) {
                    Icon(
                        imageVector = if (expanded) keyboardArrowUp else keyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 展开内容（缩进对齐 label）
            if (contentVisible && hasContent) {
                Box(
                    modifier = Modifier
                        .then(
                            if (shouldFillMaxWidth) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier
                            }
                        )
                        .drawBehind {
                            if (showTimeline && !isLast) {
                                val x = 12.dp.toPx()
                                drawLine(
                                    color = lineColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                        }
                        .padding(
                            start = if (showTimeline) 32.dp else 28.dp,
                            top = 4.dp,
                            bottom = 8.dp,
                        )
                ) {
                    content()
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ChainOfThoughtPreview() {
    // 定义步骤数据类
    data class StepData(
        val label: String,
        val icon: ImageVector?,
        val status: String?,
        val hasContent: Boolean = false,
        val hasOnClick: Boolean = false,
        val controlled: Boolean = false,
    )

    MaterialTheme {
        Scaffold(
            topBar = {
                MochiTitleBar(title = "Chain of thought", backgroundProgress = { 0f })
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier.padding(innerPadding),
            ) {
                // 受控状态示例
                var controlledExpanded by remember { mutableStateOf(false) }

                ChainOfThought(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    steps = listOf(
                        StepData("Searching the web", search, "3 results", hasContent = true),
                        StepData("Reading documents", autoAwesome, "Completed", hasOnClick = true),
                        StepData(
                            "Analyzing results (controlled)",
                            autoAwesome,
                            "In progress",
                            hasContent = true,
                            controlled = true
                        ),
                        StepData("Step without icon", null, null),
                        StepData("Final step", autoAwesome, "Done"),
                    ),
                    collapsedVisibleCount = 2,
                ) { step ->
                    val iconComposable: (@Composable () -> Unit)? = step.icon?.let {
                        {
                            Icon(
                                imageVector = it,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    val labelComposable: @Composable () -> Unit = {
                        Text(step.label, style = MaterialTheme.typography.bodyMedium)
                    }
                    val extraComposable: (@Composable () -> Unit)? = step.status?.let {
                        {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    val onClickHandler: (() -> Unit)? = if (step.hasOnClick) {
                        { /* Open bottom sheet */ }
                    } else null
                    val contentComposable: (@Composable () -> Unit)? = if (step.hasContent) {
                        {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (step.label.contains("Search")) {
                                    listOf(
                                        "example.com - Example Domain",
                                        "docs.example.com - Documentation",
                                        "blog.example.com - Blog Post"
                                    ).forEach { result ->
                                        Text(
                                            text = "• $result",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "This is expandable content showing detailed analysis. " +
                                            "It can contain multiple lines of text, code snippets, " +
                                            "or any other composable content.",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    } else null

                    if (step.controlled) {
                        // 受控版本
                        ControlledChainOfThoughtStep(
                            expanded = controlledExpanded,
                            onExpandedChange = { controlledExpanded = it },
                            icon = iconComposable,
                            label = labelComposable,
                            extra = extraComposable,
                            onClick = onClickHandler,
                            content = contentComposable,
                        )
                    } else {
                        // 非受控版本
                        ChainOfThoughtStep(
                            icon = iconComposable,
                            label = labelComposable,
                            extra = extraComposable,
                            onClick = onClickHandler,
                            content = contentComposable,
                        )
                    }
                }
            }
        }
    }
}
