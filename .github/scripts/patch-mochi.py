#!/usr/bin/env python3
"""Apply the registered compatibility patches after validating every unique anchor."""
import argparse
import hashlib
import json
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("checkout", type=Path, help="clean Mochi checkout at build-mochi.sh's revision")
parser.add_argument("--check", action="store_true", help="validate all anchors without writing source")
parser.add_argument("--json", action="store_true", help="print the component registry and anchor report")
args = parser.parse_args()
checkout = args.checkout.resolve()
root = checkout / "mochi-compose/src/commonMain/kotlin/ui/feice/mochi/basic"
pending = {}
groups = {}
current_group = None


def component(name, *, purpose, callers, verification, remove_when):
    """A patch may only be added inside a documented component group."""
    global current_group
    if name in groups or not all((name, purpose, callers, verification, remove_when)):
        raise SystemExit(f"invalid component registry entry: {name}")
    groups[name] = dict(
        purpose=purpose, callers=callers, verification=verification,
        remove_when=remove_when, anchors=[],
    )
    current_group = name


def patch(path, old, new):
    if current_group is None:
        raise SystemExit(f"unregistered patch: {path}")
    file = (root / path).resolve()
    relative = file.relative_to(checkout).as_posix()
    source = pending[file] if file in pending else file.read_text(encoding="utf-8")
    count = source.count(old)
    if not old or count != 1:
        raise SystemExit(f"anchor mismatch in {current_group}/{relative}: expected 1, found {count}")
    pending[file] = source.replace(old, new)
    groups[current_group]["anchors"].append(dict(
        file=relative,
        sha256=hashlib.sha256(old.encode("utf-8")).hexdigest(),
    ))


# Register each component next to its ordered patches. Verification below describes
# the required checks, not a claim of device validation. Removal requires migrating
# callers to an equivalent API, then rebuilding at the newly pinned revision.
component(
    "list-chevron",
    purpose="Share the native cap-height chevron with option rows and keep square icon providers out of its narrow slot.",
    callers=["khatkit-ui/uikit/mochi/MochiControls.kt", "app/feature/settings/SettingPage.kt"],
    verification="Compile app and compare settings rows, expanded arrows, large text and RTL.",
    remove_when="Upstream exposes its list chevron and preserves its native geometry with Lucide installed.",
)
patch(
    "../list/MochiListRow.kt",
    "import ui.feice.mochi.theme.MochiIcon\n",
    "",
)
patch(
    "../list/MochiListRow.kt",
    "@Composable\nprivate fun ChevronGlyph(",
    """@Composable
public fun MochiListChevron(modifier: Modifier = Modifier, color: Color = MochiListDefaults.colors().chevron) {
    ChevronGlyph(color, rememberCapBand(MochiTheme.textStyles.body).capHeight, modifier)
}

@Composable
private fun ChevronGlyph(""",
)
patch(
    "../list/MochiListRow.kt",
    'MochiIcon("list.chevron", modifier.size(width = h * 0.6f, height = h), tint = color) { slot ->',
    'modifier.size(width = h * 0.6f, height = h).let { slot ->',
)

component(
    "selection-frame",
    purpose="Give appearance previews a spoken accessibility label.",
    callers=["app/feature/settings/MochiThemePreviews.kt", "app/feature/assistant/components/ui/AvatarShapeSheet.kt"],
    verification="Compile app; manually check TalkBack labels and preview selection.",
    remove_when="Upstream SelectFrame exposes equivalent label semantics and callers have migrated.",
)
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
    ".mochiFocusRing(outerShape, inset = (-3).dp)\n                .selectable(",
    ".mochiFocusRing(outerShape, inset = (-3).dp)\n                .semantics {\n                    if (label != null) contentDescription = label\n                }\n                .selectable(",
)

component(
    "avatar-shapes",
    purpose="Apply the assistant avatar shape to the complete control and its press outline.",
    callers=["app/feature/assistant", "app/core/ui/components/ai/AssistantRow.kt", "app/feature/chat/ChatDrawer.kt"],
    verification="Compile app; manually check custom shapes, press cancellation and glass on/off.",
    remove_when="Upstream avatar and icon button accept a shared arbitrary shape without capsule-only fusion.",
)
# Role avatars apply their user-selected shape and color to the whole Mochi control.
# Keep the default button path unchanged; arbitrary avatar outlines do not participate
# in capsule-only glass deformation or button-group fusion.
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
    val host = LocalMochiHostControls.current
    val defaults = if (host != null) hostButtonDefaults(style, colors, behavior, icon = true) else null
    if (host != null && defaults != null) {""",
    """    size: Dp = MochiButtonDefaults.IconSize,
    behavior: MochiButtonBehavior = MochiButtonDefaults.behavior(),
    shape: Shape? = null,
    content: @Composable () -> Unit,
) {
    val host = LocalMochiHostControls.current
    val defaults = if (host != null) hostButtonDefaults(style, colors, behavior, icon = true) else null
    if (shape == null && host != null && defaults != null) {""",
)
patch(
    "MochiButton.kt",
    "    val spec = bodyGlassSpec(style, colors, enabled)\n    CompositionLocalProvider(LocalBarControlGlass provides (bodyGlass(spec) ?: LocalBarControlGlass.current)) {\n        ButtonCore(onClick, enabled, colors, cornerRadius, behavior, modifier.size(size), spec) {",
    "    val spec = if (shape == null) bodyGlassSpec(style, colors, enabled) else null\n    CompositionLocalProvider(LocalBarControlGlass provides (bodyGlass(spec) ?: LocalBarControlGlass.current)) {\n        ButtonCore(onClick, enabled, colors, cornerRadius, behavior, modifier.size(size), spec, containerShape = shape) {",
)
patch(
    "ButtonCore.kt",
    """    glassSpec: BodyGlassSpec? = null,
    slide: ButtonSlideHandle? = null,
    playTapHaptic: Boolean = true,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val group = LocalMochiButtonGroup.current""",
    """    glassSpec: BodyGlassSpec? = null,
    slide: ButtonSlideHandle? = null,
    playTapHaptic: Boolean = true,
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

component(
    "overscroll-viewport",
    purpose="Publish actual viewport size without lookahead measurement feedback.",
    callers=["app/RouteActivity.kt", "app/feature/explore/ExploreMarketPage.kt"],
    verification="Compile app; manually collapse/expand toolbars while overscrolling lists.",
    remove_when="Upstream overscroll measurement excludes lookahead and avoids subscribing measure to its own writes.",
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

component(
    "chip-content",
    purpose="Keep rich reasoning labels inside the library chip's interaction and layout.",
    callers=["app/core/ui/components/ai/ReasoningPicker.kt"],
    verification="Compile app; manually switch reasoning values and check disabled chip interaction.",
    remove_when="Upstream Chip provides equivalent label and trailing content slots.",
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
component(
    "dropdown-enabled",
    purpose="Pass actual enabled state to menu items instead of only dimming their content.",
    callers=["app/core/ui/components/ui/ItemActionMenu.kt", "khatkit-ui/uikit/NodeTreeRenderer.kt"],
    verification="Compile app; manually check disabled menu items, tap and drag selection.",
    remove_when="Upstream DropdownItem has an enabled constructor parameter used by item interaction.",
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

component(
    "menu-ime-insets",
    purpose="Keep dropdown and popover content above the visible keyboard.",
    callers=["app/core/ui/components/ui/Select.kt", "app/feature/workspace/WorkspaceDetailPage.kt"],
    verification="Compile app; manually open bottom-edge menus with IME open and closed.",
    remove_when="Upstream menu safe-bottom includes IME insets in both dropdown and popover.",
)
# Upstream 0.7 popover already uses WindowInsets.safeDrawing (includes IME); only the
# dropdown overlay still measures navigationBars alone.
patch(
    "menu/DropdownOverlay.kt",
    "import androidx.compose.foundation.layout.navigationBars\n",
    "import androidx.compose.foundation.layout.ime\n"
    "import androidx.compose.foundation.layout.navigationBars\n",
)
patch(
    "menu/DropdownOverlay.kt",
    "val safeBottom = WindowInsets.navigationBars.getBottom(density).toFloat()",
    """val safeBottom = maxOf(
            WindowInsets.navigationBars.getBottom(density),
            WindowInsets.ime.getBottom(density),
        ).toFloat()""",
)

component(
    "sheet-viewport",
    purpose="Use the visible finite sheet viewport, support caller-owned lazy bodies and consume handled IME.",
    callers=["app/core/ui/components/ui/PrimaryBottomSheet.kt", "khatkit-ui/uikit/mochi/MochiSheets.kt"],
    verification="Compile app and run sheet source guards; manually test lazy scrolling, IME and nested back.",
    remove_when="Upstream sheets supply equivalent visible measurement, non-scrolling body and IME consumption.",
)
patch(
    "MochiSheet.kt",
    """        // 正文的固定测量高度：底部抽屉按最高一档算并铺满至窗口底边；平板居中面板使用静止面板高度。
        val fixedContentHeight = remember(state, inset, highestTop, isCentered, centeredRect.height) {""",
    """        // KhatKit uses the visible viewport for lists and nested navigation.
        val surfaceHeight: () -> Int = remember(state, inset, highestTop, isCentered, centeredRect.height) {
            {
                if (isCentered) {
                    centeredRect.height.coerceAtLeast(0)
                } else {
                    val frame = sheetFrame(state.width, state.height.roundToInt(), state.top.value, state.largeness, inset)
                    val fixedHeight = (state.height - highestTop()).coerceAtLeast(0f).roundToInt()
                    sheetSurfaceHeight(frame, fixedHeight, state.fillsBottom)
                }
            }
        }
        // 正文的固定测量高度：底部抽屉按最高一档算并铺满至窗口底边；平板居中面板使用静止面板高度。
        val fixedContentHeight = remember(state, inset, highestTop, isCentered, centeredRect.height) {""",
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
                    if (isCentered) {
                        centeredRect.height.coerceAtLeast(0)
                    } else {
                        val frame = sheetFrame(state.width, state.height.roundToInt(), state.top.value, state.largeness, inset)
                        val fixedHeight = (state.height - highestTop()).coerceAtLeast(0f).roundToInt()
                        sheetSurfaceHeight(frame, fixedHeight, state.fillsBottom)
                    }
                },
                contentHeight = {
                    // 正文容器铺满至窗口物理底边（或居中面板高度），仅扣减键盘遮挡高度
                    (fixedContentHeight() - keyboardPadding()).coerceAtLeast(0)
                },""",
    """                height = surfaceHeight,
                contentHeight = {
                    (surfaceHeight() - keyboardPadding()).coerceAtLeast(0)
                },""",
)
patch(
    "MochiSheet.kt",
    """                                .layout { m, c ->
                                    // 内容沿用固定测量高度并直达窗口物理底边，使滚动内容与 WebView 可通透滑入透明导航栏背后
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
                val navBottom = metrics?.navBottomInsetPx?.invoke() ?: 0
                val w = (c.maxWidth - horizontal * 2).coerceAtLeast(0)
                val p = m.measure(c.copy(minWidth = w, maxWidth = w))
                layout(c.maxWidth, p.height + vertical * 2 + navBottom) { p.place(horizontal, vertical) }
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
                val navBottom = metrics?.navBottomInsetPx?.invoke() ?: 0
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
                            minHeight = (c.minHeight - vertical * 2 - navBottom).coerceAtLeast(0),
                            maxHeight = (c.maxHeight - vertical * 2 - navBottom).coerceAtLeast(0),
                        ),
                    )
                }
                val height = if (scrollable) p.height + vertical * 2 + navBottom else
                    (p.height + vertical * 2 + navBottom).coerceIn(c.minHeight, c.maxHeight)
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
    "import androidx.compose.foundation.layout.WindowInsets\n",
    "import androidx.compose.foundation.layout.WindowInsets\n"
    "import androidx.compose.foundation.layout.consumeWindowInsets\n",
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
component(
    "color-picker-actions",
    purpose="Support transactional color selection without duplicating the upstream picker body.",
    callers=["app/core/ui/components/theme/ThemePickers.kt", "khatkit-ui/uikit/mochi/KkCompat2.kt"],
    verification="Compile app; manually preview a color, cancel, reopen and confirm.",
    remove_when="Upstream ColorPickerSheet supports equivalent header/footer action slots.",
)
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
    """                onHexFocusChange = { hexFocused = it },
            )
        }
    }
}

/** 12×10 色块网格：内层圆角裁切，外层不裁切以完整承载同心选中框、浅色双衬边与浮起放大镜 */""",
    """                onHexFocusChange = { hexFocused = it },
            )
            footer?.invoke()
        }
    }
}

/** 12×10 色块网格：内层圆角裁切，外层不裁切以完整承载同心选中框、浅色双衬边与浮起放大镜 */""",
)

component(
    "nav-window-backdrop",
    purpose="Keep navigation entries mounted when RouteActivity resumes window glass after a transition.",
    callers=["app/RouteActivity.kt"],
    verification="Run NavigationStateRetentionTest; check fast scrolling, sheets and WebView isolation.",
    remove_when="Upstream preserves page composition when toggling windowGlass.",
)
patch(
    "../navigation/MochiNavHost.kt",
    """    val capture = backdrop != null && (
        demand.hasReaders ||
            (navigator.hasSlideTransition && glassOn(GlassRole.Control) && navigator.hasSharedBarGlassInSlideChain())
        )""",
    """    // Keep the composable read outside the short circuit: when backdrop changes from null
    // to non-null, inserting its group before the content would remount the navigation entries.
    val controlGlass = glassOn(GlassRole.Control)
    val capture = backdrop != null && (
        demand.hasReaders ||
            (navigator.hasSlideTransition && controlGlass && navigator.hasSharedBarGlassInSlideChain())
        )""",
)

# Expose the exact Depth implementation already used by MochiTabScaffold.
component(
    "peer-depth-transition",
    purpose="Expose the same Depth transition for assistant tabs and card UI pages.",
    callers=["app/core/ui/shell/MochiNavPages.kt", "khatkit-ui/uikit/PagedNodeTreePage.kt"],
    verification="Compile app; manually tap/swipe tabs, remove retained pages and check reduced motion.",
    remove_when="Upstream exposes an equivalent peer transition with matching retention and swipe semantics.",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    "import androidx.compose.runtime.Composable\n",
    "import androidx.compose.runtime.Composable\nimport androidx.compose.runtime.Immutable\n",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    "import ui.feice.mochi.utils.smoothstep\n",
    "import ui.feice.mochi.utils.smoothstep\nimport ui.feice.mochi.theme.MochiDefaults\n"
    "import ui.feice.mochi.theme.MochiTheme\n",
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
    """            if (paintBackground) drawRect(background)
        },
    ) {""",
    """            if (paintBackground) drawRect(backdrop)
        },
    ) {""",
)
patch(
    "../navigation/MochiTabPageTransition.kt",
    """        val shown = if (savedPages == null) {
            // 标签页数量固定，保留其组合以便快速切回。
            layers.forEach { retained.add(it.key) }
            retained.toList()
        } else {""",
    """        val shown = if (savedPages == null) {
            if (!retainPages) retained.retainAll(layers.map { it.key }.toSet())
            // 标签页数量固定，保留其组合以便快速切回。
            layers.forEach { retained.add(it.key) }
            retained.toList()
        } else {""",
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

# Shared-toolbar glass restoration is now supplied by upstream.

# Both solid and glass tab bars use this frame. Collapsing must dock at the
# navigation viewport's left edge, even when the expanded capsule is narrower.
component(
    "tabbar-collapse",
    purpose="Dock the collapsed tab control at the navigation viewport's left edge.",
    callers=["app/feature/explore/ExploreMarketPage.kt", "app/feature/assistant/detail/AssistantExtensionsPage.kt"],
    verification="Compile app; manually collapse/expand tab bars with and without accessories in all appearances.",
    remove_when="Upstream collapsed tab geometry docks at the viewport edge in both solid and glass renderers.",
)
patch(
    "MochiTabBar.kt",
    """    // 收起：有附件条时小圆贴左、搜索贴右、附件条填满中间；没有附件条时小圆留在原来的左端
    val cLeft = if (hasAccessory) 0f else left""",
    """    // 收起：小圆统一停靠到导航区域左边缘；附件条（如有）填满右侧空间
    val cLeft = 0f""",
)

# Keep the application's TextFieldState (IME composition, cursor, rich paste and
# completions) inside the upstream composer's platter, layout and glass renderer.
component(
    "composer-content",
    purpose="Preserve the app TextFieldState, attachments and trailing action inside the library composer.",
    callers=["app/feature/chat/components/ai/ChatInput.kt"],
    verification="Compile app and run draft tests; manually check IME composition, cursor, attachments and send.",
    remove_when="Upstream composer accepts equivalent text-field and trailing-action slots or TextFieldState.",
)
patch(
    "MochiComposerBar.kt",
    """    attachmentTray: (@Composable () -> Unit)? = null,
) {""",
    """    attachmentTray: (@Composable () -> Unit)? = null,
    textField: (@Composable (androidx.compose.ui.text.TextStyle, androidx.compose.ui.graphics.Color) -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {""",
)
patch(
    "MochiComposerBar.kt",
    """                    ComposerTextToolbar(Modifier.fillMaxWidth()) {""",
    """                    if (textField != null) {
                        ComposerTextToolbar(Modifier.fillMaxWidth()) { textField(resolvedTextStyle, resolvedPlaceholderColor) }
                    } else ComposerTextToolbar(Modifier.fillMaxWidth()) {""",
)
patch(
    "MochiComposerBar.kt",
    """            MochiBlurCrossfade(
                targetState = trailingMode,""",
    """            if (trailingAction != null) {
                Box(
                    Modifier.padding(bottom = 2.dp).size(MochiComposerBarDefaults.ButtonSize),
                    contentAlignment = Alignment.Center,
                ) { trailingAction() }
            } else MochiBlurCrossfade(
                targetState = trailingMode,""",
)

# Preserve long-press speech input on the demo's glass microphone button.
component(
    "composer-long-press",
    purpose="Use library microphone controls for long-press speech input in solid and glass modes.",
    callers=["app/feature/chat/components/ai/ChatInput.kt"],
    verification="Compile app; manually check tap/hold/cancel microphone with permission granted and denied.",
    remove_when="Upstream composer button exposes long-click handling in both renderers.",
)
patch(
    "MochiComposerBarDefaults.kt",
    "import androidx.compose.foundation.clickable\n",
    "import androidx.compose.foundation.clickable\nimport androidx.compose.foundation.combinedClickable\n",
)
patch(
    "MochiComposerBarDefaults.kt",
    """    colors: MochiComposerBarColors = MochiComposerBarDefaults.colors(),
    content: @Composable () -> Unit,
) {""",
    """    colors: MochiComposerBarColors = MochiComposerBarDefaults.colors(),
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {""",
)
patch(
    "MochiComposerBarDefaults.kt",
    """                .semantics { role = Role.Button }
                .clickable(interaction, indication = null, enabled = enabled, onClick = onClick),
            material = glass,""",
    """                .semantics { role = Role.Button }
                .combinedClickable(
                    interactionSource = interaction, indication = null, enabled = enabled,
                    onLongClick = onLongClick,
                    onClick = onClick,
                ),
            material = glass,""",
)
patch(
    "MochiComposerBarDefaults.kt",
    """                .semantics { role = Role.Button }
                .clickable(interaction, indication = null, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,""",
    """                .semantics { role = Role.Button }
                .combinedClickable(
                    interactionSource = interaction, indication = null, enabled = enabled,
                    onLongClick = onLongClick,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,""",
)

# Keep the largest slider's geometry and reuse the intensity slider's actual
# shader, stars and burst. Other consumers retain the original appearance.
component(
    "reasoning-slider",
    purpose="Reuse intensity effects on the largest reasoning step, respecting visibility and reduced motion.",
    callers=["app/core/ui/components/ai/ReasoningPicker.kt"],
    verification="Compile app; manually drag/step reasoning, disable it, cover its page and reduce animation.",
    remove_when="Upstream step slider offers equivalent optional effects, disabled semantics and motion handling.",
)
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
    """    LaunchedEffect(value, n, motion.gesture, reduce) {
        motion.settle(value.coerceIn(0, n - 1).toFloat(), reduce)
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
    LaunchedEffect(value, n, motion.gesture, reduce, reduceMotion, enabled, highValueEffects) {
        val target = value.coerceIn(0, n - 1)
        if (highValueEffects && enabled && !reduceMotion) {
            if (previous[0] < n - 1 && target == n - 1) fx.burstAt = fx.time
            if (previous[0] / (n - 1f) <= MochiIntensitySliderDefaults.HighFrom &&
                target / (n - 1f) > MochiIntensitySliderDefaults.HighFrom
            ) fx.revealAt = fx.time
        }
        previous[0] = target
        motion.settle(target.toFloat(), reduce || reduceMotion)
    }
    LaunchedEffect(highValueEffects, enabled, reduceMotion, n, fx, navigator, navEntry) {
        if (!highValueEffects || !enabled || reduceMotion) return@LaunchedEffect
        fun shouldTick(): Boolean =
            (high(motion.value / (n - 1f)) > 0f || fx.bursting()) && visibleInWindow &&
                !(navEntry != null && navigator?.isMovingOrCovered(navEntry) == true)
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
                val step = motion.value
                val intensity = if (highValueEffects) high(step / (n - 1f)) else 0f
                if (intensity > 0f) {
                    // The original shader fills the same G2 path as the solid track.
                    drawHighField(shader, fallbackGradient, filledPath, effectColors,
                        fill.left, fill.top, fill.width, fill.height, intensity * alpha, fx)
                    clipPath(filledPath) {
                        fx.drawStars(this, fill.left, fill.top, fill.width, fill.height, intensity * alpha)
                    }
                }
                if (highValueEffects && enabled && !reduceMotion) {
                    fx.drawBurst(this, thumbX, size.height / 2f, effectColors, alpha)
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

# A title bar and its search row share one surface and one glass source.
component(
    "title-bar-bottom-content",
    purpose="Keep title controls and their search row on one continuous scroll-edge surface.",
    callers=["app/core/ui/components/ui/mochi/MochiSettingsPageScaffold.kt"],
    verification="Compile app; manually compare title/search backgrounds at rest and while scrolling.",
    remove_when="Upstream TitleBar exposes a bottom content slot inside its background and glass provider.",
)
patch(
    "../navigation/MochiTitleBar.kt",
    """    backdrop: MochiBackdrop? = null,
) {""",
    """    backdrop: MochiBackdrop? = null,
    /** Optional search row sharing the title bar's background, glass source and occlusion bounds. */
    bottomContent: (@Composable () -> Unit)? = null,
) {""",
)
patch(
    "../navigation/MochiTitleBar.kt",
    """            MochiTitleBar(title, modifier, subtitle, navigationIcon, actions, background, barHeight, titleProgress, backgroundProgress)""",
    """            MochiTitleBar(title, modifier, subtitle, navigationIcon, actions, background, barHeight, titleProgress, backgroundProgress, bottomContent = bottomContent)""",
)
patch(
    "../navigation/MochiTitleBar.kt",
    """    val hasControls = navigationIcon != null || actions != null""",
    """    val hasControls = navigationIcon != null || actions != null || bottomContent != null""",
)
patch(
    "../navigation/MochiTitleBar.kt",
    """                TitleBarRow(title, subtitle, navigationIcon, actions, barHeight, titleProgress, desktopVis, textColor, subColor)
            }
        } else {
            TitleBarRow(title, subtitle, null, null, barHeight, titleProgress, desktopVis, textColor, subColor)
        }""",
    """                Column {
                    TitleBarRow(title, subtitle, navigationIcon, actions, barHeight, titleProgress, desktopVis, textColor, subColor)
                    bottomContent?.invoke()
                }
            }
        } else {
            TitleBarRow(title, subtitle, null, null, barHeight, titleProgress, desktopVis, textColor, subColor)
        }""",
)

# The 0.8 catalog composes its search UI around the public search bar.
component(
    "search-focus",
    purpose="Keep search focus and disabled input in the library control.",
    callers=[
        "app/core/ui/components/ui/KkSearchBar.kt",
        "app/core/ui/components/ui/KkSearchHost.kt",
        "khatkit-ui/uikit/mochi/MochiSearchAndBar.kt",
    ],
    verification="Compile app and run settings search tests; manually check focus, disabled actions and EN/ZH strings.",
    remove_when="Upstream search bar provides focus control and enabled propagation.",
)
patch(
    "MochiSearchBar.kt",
    "import androidx.compose.ui.focus.FocusRequester\n",
    "import androidx.compose.ui.focus.FocusRequester\n"
    "import androidx.compose.ui.focus.FocusState\n",
)
patch(
    "MochiSearchBar.kt",
    """    height: Dp = MochiSearchBarDefaults.Height,
) {""",
    """    height: Dp = MochiSearchBarDefaults.Height,
    enabled: Boolean = true,
    onFocusChange: ((FocusState) -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {""",
)
patch(
    "MochiSearchBar.kt",
    "    val requester = remember { FocusRequester() }",
    """    val internalRequester = remember { FocusRequester() }
    val requester = focusRequester ?: internalRequester""",
)
patch(
    "MochiSearchBar.kt",
    "                    .mochiPointerInput(fieldInteraction) {\n",
    """                    .mochiPointerInput(fieldInteraction, enabled) {
                        if (!enabled) return@mochiPointerInput
""",
)
patch(
    "MochiSearchBar.kt",
    """                        onValueChange = onQueryChange,
                        singleLine = true,""",
    """                        onValueChange = onQueryChange,
                        enabled = enabled,
                        singleLine = true,""",
)
patch(
    "MochiSearchBar.kt",
    "                            .onFocusChanged { focused = it.isFocused },",
    """                            .onFocusChanged {
                                focused = it.isFocused
                                onFocusChange?.invoke(it)
                            },""",
)
patch(
    "MochiSearchBar.kt",
    """                            if (query.isNotEmpty()) {
                                Modifier
                                    .clickable(""",
    """                            if (enabled && query.isNotEmpty()) {
                                Modifier
                                    .clickable(""",
)
patch(
    "MochiSearchBar.kt",
    "                        enabled = focused,",
    "                        enabled = enabled && focused,",
)

component(
    "haptic-profile",
    purpose="Respect the root haptic preference even in controls passing an explicit default profile.",
    callers=["app/core/ui/theme/Theme.kt"],
    verification="Switch between Off, IosLike and Rich; check switch ticks and menu opening.",
    remove_when="Upstream provides a theme-wide haptic profile.",
)
patch(
    "../utils/MochiHaptics.kt",
    "private const val TickGapMillis = 24L",
    """private const val TickGapMillis = 24L

public val LocalMochiHapticProfile: androidx.compose.runtime.ProvidableCompositionLocal<MochiHapticProfile> =
    androidx.compose.runtime.compositionLocalOf { MochiHapticProfile.IosLike }""",
)
patch(
    "../utils/MochiHaptics.kt",
    """    return remember(view, profile) {
        if (profile == MochiHapticProfile.Off || view == null) MochiHaptics.NoOp else MochiHaptics(view, profile)""",
    """    val root = LocalMochiHapticProfile.current
    val effective = if (root == MochiHapticProfile.Off || profile == MochiHapticProfile.IosLike) root else profile
    return remember(view, effective) {
        if (effective == MochiHapticProfile.Off || view == null) MochiHaptics.NoOp else MochiHaptics(view, effective)""",
)

component(
    "welcome-artwork",
    purpose="Apply the pinned demo's glass effect to the host app icon and expose its handwriting on Android.",
    callers=["app/feature/onboarding/GreetingPage.kt"],
    verification="Run GreetingPageTest and check the glass toggle, writing loop, shader fallback and reduced motion.",
    remove_when="Mochi publishes the welcome artwork as standalone composables.",
)


# Reuse the artwork from the same checkout as the library. Keep the demo's license
# headers and isolate its internal helpers from the example application's package.
def welcome_source(name, *edits, android=False):
    tree = "main/java" if android else "commonMain/kotlin"
    source = checkout / f"example/src/{tree}/ui/feice/mochi/demo/{name}.kt"
    target = checkout / f"mochi-compose/src/androidMain/kotlin/ui/feice/mochi/welcome/{source.name}"
    if target.exists():
        raise SystemExit(f"unexpected existing welcome source: {target}")
    text = source.read_text(encoding="utf-8")
    package = f"package ui.feice.mochi.demo.{source.parent.name}"
    for old, new in [(package, "package ui.feice.mochi.welcome"), *edits]:
        if text.count(old) != 1:
            raise SystemExit(f"anchor mismatch in {name}: expected 1, found {text.count(old)} for {old!r}")
        text = text.replace(old, new)
        groups[current_group]["anchors"].append(dict(
            file=source.relative_to(checkout).as_posix(),
            output=target.relative_to(checkout).as_posix(),
            sha256=hashlib.sha256(old.encode("utf-8")).hexdigest(),
        ))
    pending[target] = text
    return target


welcome_source("common/DemoShader")
welcome_source(
    "common/DemoEffects.android",
    ("import androidx.activity.compose.BackHandler\n", ""),
    ("import androidx.compose.runtime.Composable\n", ""),
    ("@Composable\ninternal fun DemoBackHandler(enabled: Boolean = true, onBack: () -> Unit) {\n"
     "    BackHandler(enabled, onBack)\n}\n", ""),
    android=True,
)
welcome_source("onboarding/GlassInk", ("import ui.feice.mochi.demo.common.createDemoShader\n", ""))
welcome_source(
    "onboarding/HelloInk",
    ("internal fun HandwrittenHello(", "public fun MochiHandwrittenHello(animate: Boolean, "),
    ("val clock = remember { Animatable(0f) }",
     "val clock = remember(animate) { Animatable(if (animate) 0f else Nihao.end + 1500f) }"),
    ("val fade = remember {", "val fade = remember(animate) {"),
    ("var index by remember {", "var index by remember(animate) {"),
    ("LaunchedEffect(Unit) {", "LaunchedEffect(animate) {\n        if (!animate) return@LaunchedEffect"),
    # Decorative writing must not vibrate on every stroke.
    ("    val haptics = rememberMochiHaptics()\n", ""),
    ("                    if (word.lift || s == word.strokes.lastIndex) haptics.tick()\n", ""),
)

art = welcome_source(
    "onboarding/Onboarding",
    ("private fun GlassDango(modifier: Modifier = Modifier, startDelay: Long = 0L) {",
     """public fun MochiGlassWelcomeIcon(
    animate: Boolean,
    modifier: Modifier = Modifier,
    startDelay: Long = 0L,
    icon: @Composable () -> Unit,
) {"""),
    ("    val haptics = rememberMochiHaptics()\n    val scope = rememberCoroutineScope()",
     "    if (!animate) {\n        Box(modifier, contentAlignment = Alignment.Center) { icon() }\n        return\n    }\n"
     "    val haptics = rememberMochiHaptics()\n    val scope = rememberCoroutineScope()"),
    ("        DangoMark(Modifier.fillMaxSize(), poke = { poke.value })",
     """        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1f + 0.04f * poke.value
                scaleY = 1f - 0.06f * poke.value
            },
            contentAlignment = Alignment.Center,
        ) { icon() }"""),
)


def welcome_section(start, end):
    text = pending[art]
    for marker in (start, end):
        if text.count(marker) != 1:
            raise SystemExit(f"welcome section anchor mismatch: {marker}")
    return text[text.index(start):text.index(end)]


# Exclude the demo's navigation, theme, settings pages and back handler.
imports = welcome_section("// Copyright", "/** 首次引导层")
pending[art] = (
    "\n".join(line for line in imports.splitlines() if not line.startswith("import ui.feice.mochi.demo.")) + "\n"
    + welcome_section("/** 演示自绘的模糊", "private const val PageCount")
    + welcome_section("/** 欢迎页团子", "// ---------- 第 2 页").replace("欢迎页团子", "欢迎页应用图标")
)

# Consumers must be able to use the same G2 drawing primitive as library controls.
component(
    "g2-shapes",
    purpose="Share library G2 primitives and logical/percentage corners with app-drawn editor surfaces.",
    callers=[
        "app/feature/chat/components/ai/ChatInput.kt",
        "app/core/ui/components/ai/MochiRichTextEditor.kt",
        "app/core/ui/components/message/ChatMessageNerdLine.kt",
    ],
    verification="Compile app; manually check editor outlines, RTL corners, resizing and reduced motion.",
    remove_when="Upstream publicly exposes equivalent draw primitives and logical/percentage corner factories.",
)
patch(
    "../shape/G2Shape.kt",
    """internal fun DrawScope.drawG2RoundRect(
    scratch: Path,
    rect: Rect,
    radius: Float,""",
    """public fun DrawScope.drawG2RoundRect(
    scratch: Path,
    rect: Rect,
    radius: Float,""",
)
patch(
    "../shape/G2Shape.kt",
    """internal fun DrawScope.drawG2RoundRect(
    scratch: Path,
    rect: Rect,
    topLeft: Float,""",
    """public fun DrawScope.drawG2RoundRect(
    scratch: Path,
    rect: Rect,
    topLeft: Float,""",
)
patch(
    "../shape/MochiContinuity.kt",
    "public fun MochiRoundedRectangle(radius: Dp): ContinuousRoundedRectangle = ContinuousRoundedRectangle(radius, MochiContinuity)",
    """public fun MochiRoundedRectangle(radius: Dp): ContinuousRoundedRectangle = ContinuousRoundedRectangle(radius, MochiContinuity)

/** Independent logical corners, preserving G2 continuity and RTL corner mapping. */
@Stable
public fun MochiRoundedRectangle(
    topStart: Dp,
    topEnd: Dp,
    bottomEnd: Dp,
    bottomStart: Dp,
): ContinuousRoundedRectangle = ContinuousRoundedRectangle(
    topStart = topStart,
    topEnd = topEnd,
    bottomEnd = bottomEnd,
    bottomStart = bottomStart,
    continuity = MochiContinuity,
)

/** Percentage corners for content whose shape changes with its measured bounds. */
@Stable
public fun MochiRoundedRectangle(percent: Int): ContinuousRoundedRectangle =
    ContinuousRoundedRectangle(percent, MochiContinuity)""",
)

# No source is touched until every registered patch has checked exactly one anchor.
if any(not group["anchors"] for group in groups.values()):
    raise SystemExit("component registry contains a group without patches")
if not args.check:
    for file, source in pending.items():
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(source, encoding="utf-8")

report = dict(
    mode="check" if args.check else "apply",
    components=groups,
    files=len(pending),
    anchors=sum(len(group["anchors"]) for group in groups.values()),
)
if args.json:
    print(json.dumps(report, ensure_ascii=False, indent=2))
else:
    print(f"Mochi {report['mode']}: {len(groups)} components, {report['files']} files, "
          f"{report['anchors']} unique anchors validated")
    for name, group in groups.items():
        print(f"  {name}: {len(group['anchors'])} anchors; {group['purpose']}")
