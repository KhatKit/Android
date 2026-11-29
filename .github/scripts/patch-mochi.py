#!/usr/bin/env python3
"""Apply KhatKit's UI compatibility patches to pinned Mochi."""
import sys
from pathlib import Path

root = Path(sys.argv[1]) / "mochi-compose/src/main/java/ui/feice/mochi/basic"


def patch(path, old, new):
    file = root / path
    source = file.read_text(encoding="utf-8")
    if source.count(old) != 1:
        raise SystemExit(f"anchor mismatch in {path}: {old}")
    file.write_text(source.replace(old, new), encoding="utf-8")


# Role avatars apply their user-selected shape and color to the whole Mochi control.
# Keep the default button path unchanged; arbitrary avatar outlines do not participate
# in capsule-only glass deformation or button-group fusion.
patch(
    "MochiSelectFrame.kt",
    "import androidx.compose.ui.semantics.Role\n",
    "import androidx.compose.ui.semantics.Role\n"
    "import androidx.compose.ui.semantics.contentDescription\n"
    "import androidx.compose.ui.semantics.semantics\n",
)
patch(
    "MochiSelectFrame.kt",
    """    cornerRadius: Dp = MochiSelectFrameDefaults.CornerRadius,
    content: @Composable () -> Unit,""",
    """    cornerRadius: Dp = MochiSelectFrameDefaults.CornerRadius,
    label: String? = null,
    content: @Composable () -> Unit,""",
)
patch(
    "MochiSelectFrame.kt",
    "Modifier.matchParentSize().selectable(",
    """Modifier.matchParentSize().semantics {
                if (label != null) contentDescription = label
            }.selectable(""",
)
patch(
    "MochiButton.kt",
    "import androidx.compose.ui.Modifier\n",
    "import androidx.compose.ui.Modifier\nimport androidx.compose.ui.graphics.Shape\n",
)
patch(
    "ButtonCore.kt",
    "import androidx.compose.ui.graphics.Outline\n",
    "import androidx.compose.ui.graphics.Outline\n"
    "import androidx.compose.ui.graphics.Shape\n"
    "import androidx.compose.ui.graphics.drawOutline\n",
)
patch(
    "ButtonCore.kt",
    "import androidx.compose.ui.draw.drawBehind\n",
    "import androidx.compose.ui.draw.drawBehind\nimport androidx.compose.ui.draw.clip\n",
)
patch(
    "MochiButton.kt",
    """    size: Dp = MochiButtonDefaults.IconSize,
    behavior: MochiButtonBehavior = MochiButtonDefaults.behavior(),
    content: @Composable () -> Unit,
) {
    val spec = bodyGlassSpec(style, colors, enabled)""",
    """    size: Dp = MochiButtonDefaults.IconSize,
    behavior: MochiButtonBehavior = MochiButtonDefaults.behavior(),
    shape: Shape? = null,
    content: @Composable () -> Unit,
) {
    val spec = if (shape == null) bodyGlassSpec(style, colors, enabled) else null""",
)
patch(
    "MochiButton.kt",
    "ButtonCore(onClick, enabled, colors, cornerRadius, behavior, modifier.size(size), spec)",
    "ButtonCore(onClick, enabled, colors, cornerRadius, behavior, modifier.size(size), spec, containerShape = shape)",
)
patch(
    "ButtonCore.kt",
    """    glassSpec: BodyGlassSpec? = null,
    slide: ButtonSlideHandle? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val group = LocalMochiButtonGroup.current""",
    """    glassSpec: BodyGlassSpec? = null,
    slide: ButtonSlideHandle? = null,
    containerShape: Shape? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val group = LocalMochiButtonGroup.current.takeIf { containerShape == null }""",
)
patch(
    "ButtonCore.kt",
    "val glass = LocalBarControlGlass.current.takeIf { group == null }",
    "val glass = LocalBarControlGlass.current.takeIf { group == null && containerShape == null }",
)
patch(
    "ButtonCore.kt",
    ".then(if (glass == null) Modifier.pressTransformLayer(visual) else Modifier)",
    """.then(if (glass == null) Modifier.pressTransformLayer(visual) else Modifier)
            .then(if (containerShape != null) Modifier.clip(containerShape) else Modifier)""",
)
patch(
    "ButtonCore.kt",
    """                val p = path.get(rect, r, 1f)
                if (group == null) {
                    if (container.alpha > 0f) drawPath(p, container)
                    if (enabled && colors.pressedContainer.alpha > 0f) {
                        val k = visual.pressAmount
                        if (k > 0.01f) drawPath(p, colors.pressedContainer, alpha = k)
                    }
                    if (colors.outline.alpha > 0f) drawPath(p, colors.outline, style = outlineStroke)
                    if (glow.intensity > 0.01f) {
                        drawGlow(glow, Outline.Generic(p), glow.center, base = container)
                    }
                } else {
                    if (colors.outline.alpha > 0f) drawPath(p, colors.outline, style = outlineStroke)
                }""",
    """                val outline = containerShape?.createOutline(size, layoutDirection, this)
                    ?: Outline.Generic(path.get(rect, r, 1f))
                if (group == null) {
                    if (container.alpha > 0f) drawOutline(outline, container)
                    if (enabled && colors.pressedContainer.alpha > 0f) {
                        val k = visual.pressAmount
                        if (k > 0.01f) drawOutline(outline, colors.pressedContainer, alpha = k)
                    }
                    if (colors.outline.alpha > 0f) drawOutline(outline, colors.outline, style = outlineStroke)
                    if (glow.intensity > 0.01f) {
                        drawGlow(glow, outline, glow.center, base = container)
                    }
                } else {
                    if (colors.outline.alpha > 0f) drawOutline(outline, colors.outline, style = outlineStroke)
                }""",
)
patch(
    "MochiAvatar.kt",
    "import androidx.compose.ui.graphics.Color\n",
    "import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.Shape\n",
)
patch(
    "MochiAvatar.kt",
    """public fun MochiAvatar(modifier: Modifier = Modifier, size: Dp = MochiAvatarDefaults.Size, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center, content = content)
}""",
    """public fun MochiAvatar(
    modifier: Modifier = Modifier,
    size: Dp = MochiAvatarDefaults.Size,
    shape: Shape = CircleShape,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.size(size).clip(shape), contentAlignment = Alignment.Center, content = content)
}""",
)
patch(
    "MochiAvatar.kt",
    """    colors: MochiButtonColors = MochiButtonDefaults.barColors(),
    content: @Composable BoxScope.() -> Unit,
) {
    MochiIconButton(onClick, modifier, enabled, colors = colors, size = size) {
        MochiAvatar(size = size - inset * 2, content = content)
    }
}""",
    """    colors: MochiButtonColors = MochiButtonDefaults.barColors(),
    shape: Shape? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    MochiIconButton(onClick, modifier, enabled, colors = colors, size = size, shape = shape) {
        MochiAvatar(size = size - inset * 2, shape = shape ?: CircleShape, content = content)
    }
}""",
)
patch(
    "MochiAvatar.kt",
    """    frameColor: Color = MochiDefaults.fill(),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.size(size).background(frameColor, CircleShape), contentAlignment = Alignment.Center) {
        MochiAvatar(size = size - inset * 2, content = content)
    }
}""",
    """    frameColor: Color = MochiDefaults.fill(),
    shape: Shape = CircleShape,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.size(size).clip(shape).background(frameColor), contentAlignment = Alignment.Center) {
        MochiAvatar(size = size - inset * 2, shape = shape, content = content)
    }
}""",
)

patch(
    "../effect/overscroll/cresto/OffsetOverscrollEffect.kt",
    """            val nextViewport = Size(placeable.width.toFloat(), placeable.height.toFloat())
            if (viewport != nextViewport) viewport = nextViewport""",
    """            // A lookahead pass can measure a different height while the toolbar animates.
            // Only publish the actual viewport. Reading it here would subscribe measure to its own writes.
            if (!isLookingAhead) {
                viewport = Size(placeable.width.toFloat(), placeable.height.toFloat())
            }""",
)

patch(
    "MochiChip.kt",
    """    leadingIcon: (@Composable () -> Unit)? = null,
    colors: MochiChipColors""",
    """    leadingIcon: (@Composable () -> Unit)? = null,
    labelContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    colors: MochiChipColors""",
)
patch(
    "MochiChip.kt",
    """            ChipLabelText(label, chipTextStyle(), if (enabled) contentColorState else null)""",
    """            if (labelContent != null) {
                labelContent()
            } else {
                ChipLabelText(label, chipTextStyle(), if (enabled) contentColorState else null)
            }
            if (trailingContent != null) {
                Spacer(Modifier.width(6.dp))
                trailingContent()
            }""",
)
patch(
    "MochiDropdownDefaults.kt",
    """    public val panel: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {""",
    """    public val panel: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
    public val enabled: Boolean = true,
) {""",
)
patch(
    "MochiDropdownDefaults.kt",
    "internal var itemEnabled: Boolean = true",
    "internal var itemEnabled: Boolean = enabled",
)

for path in ("menu/DropdownOverlay.kt", "MochiPopover.kt"):
    if "import androidx.compose.foundation.layout.ime\n" not in (root / path).read_text(encoding="utf-8"):
        patch(
            path,
            "import androidx.compose.foundation.layout.navigationBars\n",
            "import androidx.compose.foundation.layout.ime\n"
            "import androidx.compose.foundation.layout.navigationBars\n",
        )
    patch(
        path,
        "val safeBottom = WindowInsets.navigationBars.getBottom(density).toFloat()",
        """val safeBottom = maxOf(
            WindowInsets.navigationBars.getBottom(density),
            WindowInsets.ime.getBottom(density),
        ).toFloat()""",
    )

patch(
    "MochiSheet.kt",
    """        // 正文的固定测量高度：按最高一档算，换档、拖动都不变（半屏时下面一截被面板裁掉）""",
    """        // KhatKit uses the visible viewport for lists and nested navigation.
        val surfaceHeight: () -> Int = remember(state, inset, highestTop) {
            {
                val frame = sheetFrame(state.width, state.height.roundToInt(), state.top.value, state.largeness, inset)
                val fixedHeight = (state.height - highestTop()).coerceAtLeast(0f).roundToInt()
                sheetSurfaceHeight(frame, fixedHeight, state.fillsBottom)
            }
        }""",
)
patch(
    "MochiSheet.kt",
    """            fixedContentHeight,
            keyboardPadding,
            highestTop,""",
    """            surfaceHeight,
            keyboardPadding,""",
)
patch(
    "MochiSheet.kt",
    """                height = {
                    val frame = sheetFrame(state.width, state.height.roundToInt(), state.top.value, state.largeness, inset)
                    val fixedHeight = (state.height - highestTop()).coerceAtLeast(0f).roundToInt()
                    sheetSurfaceHeight(frame, fixedHeight, state.fillsBottom)
                },
                contentHeight = {
                    // 和面板正文同一截：导航栏安全区 + 键盘超出安全区的部分
                    (fixedContentHeight() - navigationBottom - keyboardPadding()).coerceAtLeast(0)
                },""",
    """                height = surfaceHeight,
                contentHeight = {
                    (surfaceHeight() - navigationBottom - keyboardPadding()).coerceAtLeast(0)
                },""",
)
patch(
    "MochiSheet.kt",
    """                                .layout { m, c ->
                                    // 内容沿用原来的固定测量高度；底部补齐仅由表面在停稳后处理。
                                    val p = m.measure(Constraints.fixed(c.maxWidth, fixedContentHeight()))
                                    layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
                                }""",
    """                                .fillMaxSize()""",
)

# Preserve the original content signature; the explicit overload also supports lazy bodies.
# Reuse the pinned library's header geometry without adding an outer scrolling viewport.
patch(
    "MochiSheet.kt",
    """public fun MochiSheetContent(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val corner = LocalMochiSheetCorner.current
    val metrics = corner as? SheetLayoutMetrics
    Column(
        modifier
            .fillMaxWidth()
            // 放不下时能竖着滚：滚到顶再往下拖、往上推还没到最高一档时，拖的是面板（见 MochiSheet）
            .verticalScroll(rememberScrollState())
            .layout { m, c ->
                val horizontal = sheetStableHorizontalInset(metrics, corner)
                val vertical = sheetStableTopInset(metrics, corner)
                val w = (c.maxWidth - horizontal * 2).coerceAtLeast(0)
                val p = m.measure(c.copy(minWidth = w, maxWidth = w))
                layout(c.maxWidth, p.height + vertical * 2) { p.place(horizontal, vertical) }
            },
        verticalArrangement = verticalArrangement,
        content = content,
    )
}""",
    """public fun MochiSheetContent(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    MochiSheetContent(
        modifier = modifier,
        verticalArrangement = verticalArrangement,
        scrollable = true,
        content = content,
    )
}

/**
 * The original overload keeps library-owned scrolling. Pass [scrollable] = false for a
 * caller-owned lazy list or scroller. Its finite viewport excludes the concentric insets;
 * the surrounding sheet remains the owner of IME, navigation safety and drag coordination.
 */
@Composable
public fun MochiSheetContent(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    scrollable: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val corner = LocalMochiSheetCorner.current
    val metrics = corner as? SheetLayoutMetrics
    Column(
        modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .layout { m, c ->
                val horizontal = sheetStableHorizontalInset(metrics, corner)
                val vertical = sheetStableTopInset(metrics, corner)
                val w = (c.maxWidth - horizontal * 2).coerceAtLeast(0)
                val p = if (scrollable) {
                    // Keep the original scroll viewport, measurement and nested-scroll behavior.
                    m.measure(c.copy(minWidth = w, maxWidth = w))
                } else {
                    check(c.hasBoundedHeight) { "Non-scrolling sheet content requires a bounded height" }
                    m.measure(
                        c.copy(
                            minWidth = w,
                            maxWidth = w,
                            minHeight = (c.minHeight - vertical * 2).coerceAtLeast(0),
                            maxHeight = (c.maxHeight - vertical * 2).coerceAtLeast(0),
                        ),
                    )
                }
                val height = if (scrollable) p.height + vertical * 2 else
                    (p.height + vertical * 2).coerceIn(c.minHeight, c.maxHeight)
                layout(c.maxWidth, height) { p.place(horizontal, vertical) }
            },
        verticalArrangement = verticalArrangement,
        content = content,
    )
}""",
)

# The sheet already lifts/shrinks its content for the keyboard. Consume that bottom
# IME inset for descendants without adding padding or consuming other system sides.
patch(
    "MochiSheet.kt",
    "import androidx.compose.foundation.layout.displayCutout\n",
    "import androidx.compose.foundation.layout.consumeWindowInsets\n"
    "import androidx.compose.foundation.layout.displayCutout\n",
)
patch(
    "MochiSheet.kt",
    """                                    layout(p.width, p.height + k) { p.place(0, 0) }
                                },""",
    """                                    layout(p.width, p.height + k) { p.place(0, 0) }
                                }
                                .consumeWindowInsets(WindowInsets.ime.only(WindowInsetsSides.Bottom)),""",
)

# Keep the upstream picker body; consumers may supply transactional header/footer actions.
patch(
    "../picker/MochiColorPicker.kt",
    """    recents: List<Color> = emptyList(),
    onDismiss: () -> Unit = {},
) {""",
    """    recents: List<Color> = emptyList(),
    onDismiss: () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {""",
)
patch(
    "../picker/MochiColorPicker.kt",
    """        MochiSheetScaffold(
            header = {""",
    """        MochiSheetScaffold(
            header = header ?: {""",
)
patch(
    "../picker/MochiColorPicker.kt",
    """            }
        }
    }
}

/** 网格：第一行灰阶，下面 12 种色相从深到浅 */""",
    """            }
            footer?.invoke()
        }
    }
}

/** 网格：第一行灰阶，下面 12 种色相从深到浅 */""",
)

# Expose the exact Depth implementation already used by MochiTabScaffold.
patch(
    "../navigation/MochiTabPageTransition.kt",
    "import androidx.compose.runtime.Composable\n",
    "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.Immutable\n",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    "import ui.feice.mochi.utils.smoothstep\n",
    "import ui.feice.mochi.utils.smoothstep\nimport ui.feice.mochi.theme.MochiDefaults\nimport ui.feice.mochi.theme.MochiTheme\n",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    """    background: Color,
    modifier: Modifier = Modifier,
    link: TabBarLink? = null,""",
    """    background: Color,
    modifier: Modifier = Modifier,
    backdrop: Color = background,
    retainPages: Boolean = true,
    link: TabBarLink? = null,""",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    """        modifier.then(swipe).drawBehind {
            if (layers.size > 1) drawRect(background)
        },""",
    """        modifier.then(swipe).drawBehind {
            if (layers.size > 1) drawRect(backdrop)
        },""",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    """        layers.forEach { retained.add(it.key) }
        val shown = retained.toList()""",
    """        if (!retainPages) retained.retainAll(layers.map { it.key }.toSet())
        layers.forEach { retained.add(it.key) }
        val shown = retained.toList()""",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    """/**
 * 这一页此刻是否在场（在 [MochiTabPageTransition] 里显示或正在过渡）。""",
    """/**
 * The only peer transition currently exposed by this pinned library source.
 * The implementation is MochiTabPageTransition, also used by MochiTabScaffold.
 */
@Immutable
public class MochiPeerTransitionSpec private constructor() {
    public companion object {
        /** In-place scale and fade, with the same spring and gesture as MochiTabScaffold. */
        public val Depth: MochiPeerTransitionSpec = MochiPeerTransitionSpec()
    }
}

/**
 * Public entry point for the same retained, state-saving Depth transition used by MochiTabScaffold.
 * [pages] enables library-owned horizontal dragging; [onPageChange] is called only after a drag commits.
 * Clicks and external selection changes use [targetState] and the same transition path.
 * Only Depth is exposed: there is no Slide style or configurable scale/spring.
 * [pages] is forwarded unchanged; [direction] is unused because Depth has no horizontal translation.
 * Retained content can outlive entries removed from [pages]; callers must handle obsolete keys.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
public fun <T : Any> MochiPeerTransition(
    targetState: T,
    modifier: Modifier = Modifier,
    pages: List<T>? = null,
    onPageChange: (T) -> Unit = {},
    direction: (from: T, to: T) -> Int = { from, to ->
        if (pages != null) pages.indexOf(to).compareTo(pages.indexOf(from)) else 1
    },
    background: Color = MochiDefaults.groupedBackground(),
    backdrop: Color = MochiTheme.colorScheme.surfaceContainerHighest,
    spec: MochiPeerTransitionSpec = MochiPeerTransitionSpec.Depth,
    retainPages: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    check(spec === MochiPeerTransitionSpec.Depth)
    MochiTabPageTransition(
        targetState = targetState,
        pages = pages,
        onPageChange = onPageChange,
        background = background,
        modifier = modifier,
        backdrop = backdrop,
        retainPages = retainPages,
        content = content,
    )
}

/**
 * 这一页此刻是否在场（在 [MochiTabPageTransition] 里显示或正在过渡）。""",
)

# Keep the shared toolbar's glass layer populated while its page is carried.
# Suppressing LiquidGlassNode during recording can leave its cached layer empty
# after the navigation host returns the button to normal page drawing.
patch(
    "../navigation/MochiNavBarItem.kt",
    """            GlassDrawSuppression.depth++
            try {
                layer.record { this@draw.drawContent() }
            } finally {
                GlassDrawSuppression.depth--
            }""",
    """            layer.record { this@draw.drawContent() }""",
)

# Both solid and glass tab bars use this frame. Collapsing must dock at the
# navigation viewport's left edge, even when the expanded capsule is narrower.
patch(
    "MochiTabBar.kt",
    """    // 收起：有附件条时小圆贴左、搜索贴右、附件条填满中间；没有附件条时小圆留在原来的左端
    val cLeft = if (hasAccessory) 0f else left""",
    """    // 收起：小圆统一停靠到导航区域左边缘；附件条（如有）填满右侧空间
    val cLeft = 0f""",
)

# Keep the largest slider's geometry and reuse the intensity slider's actual
# shader, stars and burst. Other consumers retain the original appearance.
for old, new in (
    ("private fun high(v: Float)", "internal fun high(v: Float)"),
    ("private fun DrawScope.drawHighField(", "internal fun DrawScope.drawHighField("),
    ("private class HighEffects {", "internal class HighEffects {"),
    ("private class HighFieldShader {", "internal class HighFieldShader {"),
    ("private class FallbackFieldCache {", "internal class FallbackFieldCache {"),
):
    patch("MochiIntensitySlider.kt", old, new)

patch(
    "MochiStepSlider.kt",
    "import androidx.compose.runtime.mutableStateOf\n",
    """import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.disabled
import kotlinx.coroutines.flow.first
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.navigation.LocalMochiNavEntry
import ui.feice.mochi.navigation.LocalMochiNavigator
import ui.feice.mochi.theme.MochiGraphics
""",
)
patch(
    "MochiStepSlider.kt",
    """    colors: MochiStepSliderColors = MochiStepSliderDefaults.colors(),
) {""",
    """    colors: MochiStepSliderColors = MochiStepSliderDefaults.colors(),
    highValueEffects: Boolean = false,
    reduceMotion: Boolean = mochiReduceMotion(),
) {""",
)
patch(
    "MochiStepSlider.kt",
    """    LaunchedEffect(value, n) {
        val target = value.coerceIn(0, n - 1).toFloat()
        if (!dragging && pos.value != target) pos.animateTo(target, SnapSpring)
    }""",
    """    val fx = remember(highValueEffects, reduceMotion) { HighEffects() }
    val effectColors = MochiIntensitySliderDefaults.colors()
    val shaders = MochiGraphics.shaders
    val shader = remember(highValueEffects, shaders) {
        if (highValueEffects && shaders) HighFieldShader() else null
    }
    var frame by remember { mutableLongStateOf(0L) }
    var visibleInWindow by remember { mutableStateOf(true) }
    val navigator = LocalMochiNavigator.current
    val navEntry = LocalMochiNavEntry.current
    val previous = remember { intArrayOf(value) }
    LaunchedEffect(value, n, reduceMotion, enabled, highValueEffects) {
        val target = value.coerceIn(0, n - 1)
        if (highValueEffects && enabled && !reduceMotion) {
            if (previous[0] < n - 1 && target == n - 1) fx.burstAt = fx.time
            if (previous[0] / (n - 1f) <= MochiIntensitySliderDefaults.HighFrom &&
                target / (n - 1f) > MochiIntensitySliderDefaults.HighFrom
            ) fx.revealAt = fx.time
        }
        previous[0] = target
        if (!dragging) {
            if (reduceMotion) pos.snapTo(target.toFloat())
            else pos.animateTo(target.toFloat(), SnapSpring)
        }
    }
    LaunchedEffect(highValueEffects, enabled, reduceMotion, n, fx, navigator, navEntry) {
        if (!highValueEffects || !enabled || reduceMotion) return@LaunchedEffect
        fun shouldTick(): Boolean {
            val p = if (dragPos.isNaN()) pos.value else dragPos
            return (high(p / (n - 1f)) > 0f || fx.bursting()) && visibleInWindow &&
                !(navEntry != null && navigator?.isMovingOrCovered(navEntry) == true)
        }
        while (true) {
            snapshotFlow { shouldTick() }.first { it }
            var previousFrame = 0L
            while (shouldTick()) {
                withFrameNanos { now ->
                    fx.step(if (previousFrame == 0L) 0f else ((now - previousFrame) / 1e9f).coerceAtMost(0.1f))
                    previousFrame = now
                    frame = now
                }
            }
        }
    }
    val fallbackGradient = remember { FallbackFieldCache() }""",
)
patch(
    "MochiStepSlider.kt",
    """                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0, n - 1).toFloat(), 0f..(n - 1).toFloat(), n - 2)
                if (enabled) {""",
    """                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0, n - 1).toFloat(), 0f..(n - 1).toFloat(), n - 2)
                if (!enabled) disabled()
                if (enabled) {""",
)
patch(
    "MochiStepSlider.kt",
    "Modifier.pointerInput(n, rtl) {",
    "Modifier.pointerInput(n, rtl, reduceMotion) {",
)
patch(
    "MochiStepSlider.kt",
    "scope.launch { press.animateTo(1f, MochiMotionTokens.PressDown) }",
    "scope.launch { if (!reduceMotion) press.animateTo(1f, MochiMotionTokens.PressDown) }",
)
patch(
    "MochiStepSlider.kt",
    "scope.launch { press.animateTo(0f, MochiMotionTokens.PressRelease) }",
    "scope.launch { if (reduceMotion) press.snapTo(0f) else press.animateTo(0f, MochiMotionTokens.PressRelease) }",
)
patch(
    "MochiStepSlider.kt",
    "pos.animateTo(current.coerceIn(0, n - 1).toFloat(), SnapSpring)",
    """if (reduceMotion) pos.snapTo(current.coerceIn(0, n - 1).toFloat())
                                        else pos.animateTo(current.coerceIn(0, n - 1).toFloat(), SnapSpring)""",
)
patch(
    "MochiStepSlider.kt",
    """                                    dragPos = Float.NaN
                                    pos.animateTo(target.toFloat(), SnapSpring)""",
    """                                    dragPos = Float.NaN
                                    if (reduceMotion) pos.snapTo(target.toFloat())
                                    else pos.animateTo(target.toFloat(), SnapSpring)""",
)
patch(
    "MochiStepSlider.kt",
    """            .height(MochiStepSliderDefaults.Height)
            .semantics {""",
    """            .height(MochiStepSliderDefaults.Height)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                visibleInWindow = bounds.width > 0f && bounds.height > 0f
            }
            .semantics {""",
)
patch(
    "MochiStepSlider.kt",
    """            .drawBehind {
                val alpha = if (enabled) 1f else MochiDefaults.DisabledAlpha""",
    """            .drawBehind {
                @Suppress("UNUSED_EXPRESSION")
                frame
                val alpha = if (enabled) 1f else MochiDefaults.DisabledAlpha""",
)
patch(
    "MochiStepSlider.kt",
    """                drawPath(fillPath.get(fill, h / 2f, ControlSmoothing), colors.fill, alpha = alpha)
                // 拇指""",
    """                val filledPath = fillPath.get(fill, h / 2f, ControlSmoothing)
                drawPath(filledPath, colors.fill, alpha = alpha)
                val intensity = if (highValueEffects) high(p / (n - 1f)) else 0f
                if (intensity > 0f) {
                    // The original shader fills the same G2 path as the solid track.
                    drawHighField(shader, fallbackGradient, filledPath, effectColors,
                        fill.left, fill.top, fill.width, fill.height, intensity * alpha, fx)
                    clipPath(filledPath) {
                        fx.drawStars(this, fill.left, fill.top, fill.width, fill.height, intensity * alpha)
                    }
                }
                if (highValueEffects && enabled && !reduceMotion) {
                    fx.drawBurst(this, thumbX, size.height / 2f, effectColors)
                }
                // 拇指""",
)
patch(
    "MochiStepSlider.kt",
    """if (covered) drawCircle(colors.tickOnFill, dot, Offset(x, size.height / 2f), alpha = alpha)""",
    """if (covered) {
                        drawCircle(colors.tickOnFill, dot, Offset(x, size.height / 2f), alpha = alpha * (1f - intensity))
                    }""",
)
