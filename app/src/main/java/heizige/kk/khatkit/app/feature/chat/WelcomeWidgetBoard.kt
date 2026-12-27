package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.terminal.TerminalPluginInfo
import heizige.kk.khatkit.app.feature.chat.data.ALL_TOOLS_WIDGET
import heizige.kk.khatkit.app.feature.chat.data.ChatWelcomeState
import heizige.kk.khatkit.app.feature.chat.data.TERMINAL_WIDGET
import heizige.kk.khatkit.app.feature.chat.data.WidgetGridGeometry
import heizige.kk.khatkit.app.feature.chat.helper.ChatWelcomeManager
import heizige.kk.khatkit.app.feature.chat.helper.WidgetMoveState
import heizige.kk.khatkit.app.feature.chat.helper.WidgetResizeState
import heizige.kk.khatkit.app.feature.chat.helper.widgetRects
import heizige.kk.khatkit.card.CardStrings
import heizige.kk.khatkit.uikit.mochi.rememberKkHaptics
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.navigation.mochiNavSource
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.shape.mochiBorder
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** 卡片清单允许同时跨行和跨列；排序、预览与触摸命中共享同一份网格坐标。 */
@Composable
internal fun WelcomeWidgetBoard(
    state: ChatWelcomeState,
    locales: List<String>,
    manager: ChatWelcomeManager,
    editing: Boolean,
) {
    val nav = LocalKkNavController.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKkHaptics()
    val reduceMotion = rememberKkReduceMotion()
    val move = remember(editing) { WidgetMoveState(scope) }
    val names = state.names
    val sizes = names.map(state::size)
    val corner = MochiListDefaults.SectionCorner
    val shape = MochiRoundedRectangle(corner)
    val color = MochiDefaults.groupedContainer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val geometry = with(LocalDensity.current) {
            WidgetGridGeometry.of(constraints.maxWidth, WidgetGridGeometry.Gap.roundToPx(), WidgetGridGeometry.MaxCell.roundToPx())
        }
        val rects = remember(sizes, geometry) { widgetRects(sizes, geometry) }
        val slots by rememberUpdatedState(remember(names, rects) { names.zip(rects).toMap() })
        WidgetGrid(rects) {
            names.forEachIndexed { index, name ->
                key(name) {
                    val widget = state.enabledWidgets[name]
                    val title = when (name) {
                        ALL_TOOLS_WIDGET -> stringResource(R.string.explore_market_cards_page_title)
                        TERMINAL_WIDGET -> stringResource(R.string.chat_widget_terminal_name)
                        else -> CardStrings(requireNotNull(widget).card.manifest, locales).widgetTitle
                    }
                    val target = when (name) {
                        ALL_TOOLS_WIDGET -> Screen.ExploreCards()
                        TERMINAL_WIDGET -> Screen.Plugin(TerminalPluginInfo.ID)
                        else -> if (widget?.card?.manifest?.supportsUser() == true) Screen.CardWidget(name, title) else null
                    }
                    val source = "welcome:$name"
                    val size = sizes[index]
                    val limits = state.limits(name)
                    val resize = remember(editing) { WidgetResizeState(scope) }
                    val lifted = move.lifted(name)
                    val editingModifier = if (editing) {
                        Modifier.resizeSemantics(
                            description = stringResource(R.string.chat_widget_size, title, size.width, size.height),
                            size = size,
                            limits = limits,
                            labels = listOf(
                                stringResource(R.string.chat_widget_wider), stringResource(R.string.chat_widget_narrower),
                                stringResource(R.string.chat_widget_taller), stringResource(R.string.chat_widget_shorter),
                            ),
                            onResize = { manager.setSize(name, it) },
                            extra = listOfNotNull(
                                if (index > 0) stringResource(R.string.chat_widget_move_earlier) to index - 1 else null,
                                if (index < names.lastIndex) stringResource(R.string.chat_widget_move_later) to index + 1 else null,
                            ).map { (label, position) ->
                                CustomAccessibilityAction(label) {
                                    manager.moveItem(name, position)
                                    manager.persistOrder()
                                    true
                                }
                            },
                        ).pointerInput(name, geometry) {
                            fun drop() {
                                move.drop(slots[name]?.topLeft ?: Offset.Zero, reduceMotion)
                                haptics.dragStopped()
                                manager.persistOrder()
                            }
                            detectDragGestures(
                                onDragStart = {
                                    move.start(name, slots.getValue(name).topLeft)
                                    haptics.dragStarted()
                                },
                                onDragEnd = ::drop,
                                onDragCancel = ::drop,
                            ) { change, amount ->
                                change.consume()
                                val center = move.drag(amount) + slots.getValue(name).size.let { Offset(it.width / 2, it.height / 2) }
                                val hit = slots.entries.firstOrNull { center in it.value }?.key
                                if (hit != move.hovered && hit != null && hit != name) {
                                    manager.moveItem(name, slots.keys.indexOf(hit))
                                    haptics.tick()
                                }
                                move.hovered = hit
                            }
                        }
                    } else Modifier
                    Box(Modifier.zIndex(if (lifted || resize.edge != null) 1f else 0f).then(editingModifier)) {
                        if (lifted) Box(Modifier.matchParentSize().background(MochiDefaults.fill(), shape))
                        Box(
                            Modifier.matchParentSize().widgetResizePreview(resize.preview)
                                .graphicsLayer {
                                    val offset = move.translation(name, slots[name]?.topLeft ?: Offset.Zero)
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                        ) {
                            val open = if (!editing && target != null && nav != null) {
                                Modifier.mochiNavSource(source, corner, color)
                                    .mochiPressDeform()
                                    .mochiPressGlow(rememberMochiGlowState(), shape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                        onClickLabel = title,
                                        onClick = { nav.navigate(target, source = source) },
                                    )
                            } else Modifier
                            Box(Modifier.matchParentSize().then(open).background(color, shape).clip(shape)) {
                                if (widget == null) {
                                    ShortcutTile(title, name == TERMINAL_WIDGET)
                                } else {
                                    WidgetTileContent(widget, title, corner, editing || widget.loading, manager)
                                }
                            }
                            if (editing) {
                                Box(Modifier.matchParentSize().mochiBorder(2.dp, MochiTheme.colorScheme.primary, shape)) {
                                    if (limits.resizable && move.name != name) {
                                        WidgetResizeHandles(size, limits, geometry, resize, haptics, reduceMotion) {
                                            manager.setSize(name, it)
                                        }
                                    }
                                    resize.cells?.let { WidgetSizeReadout(it) }
                                    if (name != ALL_TOOLS_WIDGET && resize.edge == null && !lifted) {
                                        MochiIconButton(
                                            modifier = Modifier.align(Alignment.TopEnd).offset(10.dp, (-10).dp),
                                            size = 44.dp,
                                            onClick = {
                                                if (name == TERMINAL_WIDGET) manager.setTerminalEnabled(false)
                                                else manager.setEnabled(name, false)
                                            },
                                        ) {
                                            MochiLucideIcon("x", contentDescription = stringResource(R.string.chat_widget_remove, title))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutTile(title: String, terminal: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val icon = if (terminal) "terminal" else "layout-grid"
        if (maxWidth < 120.dp) {
            MochiLucideIcon(icon, contentDescription = title)
        } else {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().padding(horizontal = MochiListDefaults.RowPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiLucideIcon(icon, tint = MochiTheme.colorScheme.primary)
                Text(
                    title, Modifier.weight(1f).padding(start = MochiListDefaults.RowPadding),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurface,
                    maxLines = 1,
                    minFontScale = 0.75f,
                    overflow = TextOverflow.Ellipsis,
                )
                MochiLucideIcon("chevron-right", size = 16.dp, tint = MochiTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
