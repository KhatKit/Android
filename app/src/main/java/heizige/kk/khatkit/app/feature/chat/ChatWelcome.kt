package heizige.kk.khatkit.app.feature.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.icons.navigation.refresh
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.utility.check
import heizige.kk.khatkit.app.core.ui.icons.utility.dashboard
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.icons.utility.terminal
import heizige.kk.khatkit.app.core.util.recommendedTools
import heizige.kk.khatkit.app.core.util.toolCategory
import heizige.kk.khatkit.app.core.util.toolDescription
import heizige.kk.khatkit.app.core.util.toolTitle
import heizige.kk.khatkit.app.feature.chat.data.ChatWelcomeState
import heizige.kk.khatkit.app.feature.chat.helper.ChatWelcomeManager
import heizige.kk.khatkit.app.feature.tools.ToolCatalogueViewModel
import heizige.kk.khatkit.app.feature.tools.ToolCatalogueWidget
import heizige.kk.khatkit.app.feature.tools.ToolEntryIcon
import heizige.kk.khatkit.card.CardStrings
import heizige.kk.khatkit.hub.CardIndexEntry
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import heizige.kk.khatkit.uikit.mochi.LocalKkEffectsEnabled
import heizige.kk.khatkit.uikit.mochi.MochiTooltipIconButton
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import kotlinx.coroutines.awaitCancellation
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransition
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.content.MochiMorphIcon
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiTheme

/** An independent overlay: it never changes message-list keys or scroll indices. */
@Composable
internal fun ChatWelcomeHost(
    visible: Boolean,
    sessionKey: String,
    manager: ChatWelcomeManager,
    inputBarHeight: Dp,
    topInset: Dp,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val state by manager.state.collectAsStateWithLifecycle()
    val revision by manager.provider.cardCatalogueRevision.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val locales = remember(configuration) {
        (0 until configuration.locales.size()).map { configuration.locales[it].toLanguageTag() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(visible, revision, locales, lifecycle) {
        if (visible) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                manager.prepare(locales, revision)
                awaitCancellation()
            } finally {
                manager.pause()
            }
        }
    }
    AnimatedVisibility(visible = visible, modifier = modifier, enter = fadeIn(), exit = fadeOut()) {
        ChatWelcome(sessionKey, state, locales, manager, inputBarHeight, topInset, listState)
    }
}

@Composable
private fun ChatWelcome(
    sessionKey: String,
    state: ChatWelcomeState,
    locales: List<String>,
    manager: ChatWelcomeManager,
    inputBarHeight: Dp,
    topInset: Dp,
    listState: LazyListState,
) {
    var variation by rememberSaveable(sessionKey) { mutableIntStateOf(0) }
    val catalogue: ToolCatalogueViewModel = hiltViewModel(key = "welcome-tool-catalogue")
    val tools by catalogue.state.collectAsStateWithLifecycle()
    val headerIcons by catalogue.headerIcons.collectAsStateWithLifecycle()
    val recommendations = remember(tools.cards, sessionKey, variation) {
        recommendedTools(tools.cards, sessionKey.hashCode(), variation)
    }
    val nav = LocalKkNavController.current
    // U7b-2：显隐交给 MochiSheetState（show/hide）。不挂 mochiSheetBackdrop：欢迎页只是聊天页里透明的一块，
    // 那个修饰符在面板弹出过冲时会在它下面铺一层黑底，整页闪一下。
    val widgetSheet = rememberMochiSheetState()
    // 小组件编辑态：描边 + 拖边框改尺寸 + 拖卡片换位 + 移除 / 添加；由标题右侧的编辑按钮切换。
    var editing by rememberSaveable(sessionKey) { mutableStateOf(false) }
    val widgets = remember(state.widgets) { state.widgets.filter { it.enabled } }
    val hasWidgetOptions = state.widgets.isNotEmpty() || state.terminalAvailable
    val hasEnabledWidgets = widgets.isNotEmpty() || state.terminalEnabled
    // 编辑态里把最后一个也移除了：没东西可编辑，退回「添加小组件」那一行。
    LaunchedEffect(hasEnabledWidgets) { if (!hasEnabledWidgets) editing = false }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = MochiListDefaults.RowPadding,
            end = MochiListDefaults.RowPadding,
            top = topInset + MochiListDefaults.HeaderGap,
            bottom = inputBarHeight + MochiListDefaults.RowPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        // 这一区常驻：没有开着的组件时，标题右侧是管理入口、列表里是全宽「添加小组件」；
        // 有组件时标题按钮切编辑态，编辑态的网格末尾多一格「添加小组件」打开管理 sheet。
        if (hasWidgetOptions) {
            item(key = "widgets", contentType = "section") {
                val manage = !hasEnabledWidgets
                Column {
                    WelcomeSection(
                        stringResource(R.string.chat_widgets),
                        if (!manage && editing) check else edit,
                        stringResource(
                            when {
                                manage -> R.string.chat_widgets_manage
                                editing -> R.string.chat_widgets_done
                                else -> R.string.chat_widgets_edit
                            },
                        ),
                        onClick = { if (manage) widgetSheet.show() else editing = !editing },
                    )
                    if (!hasEnabledWidgets) {
                        AddWidgetRow { widgetSheet.show() }
                    } else {
                        WelcomeWidgetBoard(
                            widgets = widgets,
                            locales = locales,
                            manager = manager,
                            terminalEnabled = state.terminalEnabled,
                            editing = editing,
                            onAdd = { widgetSheet.show() },
                        )
                    }
                }
            }
        }
        if (!hasEnabledWidgets) {
            item(key = "all_tools", contentType = "widget") {
                ToolCatalogueWidget()
            }
        }
        item(key = "recommendations", contentType = "section") {
            Column {
                WelcomeSection(
                    stringResource(R.string.chat_welcome_ideas), refresh,
                    stringResource(R.string.chat_welcome_shuffle),
                    onClick = {
                        when {
                            tools.cards.size > recommendations.size -> variation++
                            tools.cards.isNotEmpty() && !tools.complete -> catalogue.loadMore()
                            else -> catalogue.refresh()
                        }
                    },
                    loading = tools.loading,
                )
                val content = WelcomeRecommendations(
                    recommendations,
                    loading = tools.loading && recommendations.isEmpty(),
                    error = tools.error,
                )
                MochiBlurCrossfade(
                    targetState = content,
                    modifier = Modifier.fillMaxWidth(),
                    transition = welcomeContentTransition(),
                    contentAlignment = Alignment.TopStart,
                ) { displayed ->
                    Column(Modifier.fillMaxWidth()) {
                        if (displayed.entries.isNotEmpty()) {
                            WelcomeRecommendedTools(
                                displayed.entries, locales, tools.opening, headerIcons,
                                interactive = displayed == content,
                            ) { entry ->
                                val sourcePage = nav?.current as? Screen.Chat ?: return@WelcomeRecommendedTools
                                catalogue.open(entry) {
                                    if (nav.current == sourcePage) {
                                        nav.navigate(Screen.CardWidget(entry.name, entry.toolTitle(locales)))
                                    }
                                }
                            }
                        } else if (displayed.loading) {
                            KkLoadingSkeleton(Modifier.padding(horizontal = MochiListDefaults.RowPadding), rows = 2)
                        } else if (displayed.error == null) {
                            Text(
                                stringResource(R.string.chat_welcome_no_recommended_cards),
                                Modifier.padding(horizontal = MochiListDefaults.RowPadding),
                                style = MochiTheme.textStyles.body,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        displayed.error?.let { error ->
                            Text(
                                error,
                                Modifier.padding(horizontal = MochiListDefaults.RowPadding),
                                style = MochiTheme.textStyles.footnote,
                                color = MochiTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
    PrimaryBottomSheet(
        state = widgetSheet,
        title = stringResource(R.string.chat_widgets_manage),
        imageVector = edit,
        onDismiss = { widgetSheet.hide() },
        scrollable = false,
    ) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            mochiListSection(key = "widget_options") {
                rows(state.widgets, key = { it.card.manifest.name }) { widget ->
                    val strings = remember(widget.card.manifest, locales) { CardStrings(widget.card.manifest, locales) }
                    MochiListRow(
                        title = strings.widgetTitle,
                        subtitle = strings.description.takeIf { it.isNotBlank() },
                        onClick = { manager.setEnabled(widget.card.manifest.name, !widget.enabled) },
                        leading = {
                            Icon(dashboard, null, Modifier.size(24.dp), tint = MochiTheme.colorScheme.onSurfaceVariant)
                        },
                        leadingStyle = MochiListLeadingStyle.Symbol,
                        trailing = {
                            KkSwitch(
                                checked = widget.enabled,
                                onCheckedChange = { manager.setEnabled(widget.card.manifest.name, it) },
                            )
                        },
                    )
                }
                if (state.terminalAvailable) {
                    row(key = "terminal") {
                        MochiListRow(
                            title = stringResource(R.string.chat_welcome_terminal_shortcut),
                            subtitle = stringResource(R.string.chat_welcome_terminal_shortcut_desc),
                            onClick = { manager.setTerminalEnabled(!state.terminalEnabled) },
                            leading = {
                                Icon(terminal, null, Modifier.size(24.dp), tint = MochiTheme.colorScheme.onSurfaceVariant)
                            },
                            leadingStyle = MochiListLeadingStyle.Symbol,
                            trailing = {
                                KkSwitch(
                                    checked = state.terminalEnabled,
                                    onCheckedChange = manager::setTerminalEnabled,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 分组标题和卡片共用一个列表项；操作按钮保留 44dp 触摸区域。 */
@Composable
private fun WelcomeSection(
    title: String,
    icon: ImageVector,
    action: String,
    onClick: () -> Unit,
    loading: Boolean = false,
) {
    // 和 Mochi 的分组小标题对齐：标题缩进到卡片内文字起点（16dp 页面边距 + 16dp 行内边距）
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = MochiListDefaults.HeaderGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.weight(1f).padding(horizontal = MochiListDefaults.TextRowPadding),
            style = MochiTheme.textStyles.navTitle,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        WelcomeRefreshButton(action, icon, loading, onClick, Modifier.size(44.dp))
    }
}

/** Retain the button's center and touch target while replacing only its icon. */
@Composable
internal fun WelcomeRefreshButton(
    label: String,
    icon: ImageVector,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val reduceMotion = rememberKkReduceMotion()
    MochiTooltipIconButton(label, onClick = onClick, modifier = modifier, enabled = enabled && !loading) {
        MochiBlurCrossfade(targetState = loading, transition = welcomeContentTransition()) { busy ->
            if (busy) {
                KkProgressIndicator(modifier = Modifier.size(20.dp))
            } else if (reduceMotion) {
                Icon(icon, null, Modifier.size(20.dp), tint = MochiTheme.colorScheme.onSurfaceVariant)
            } else {
                MochiMorphIcon(icon, tint = MochiTheme.colorScheme.onSurfaceVariant, size = 20.dp)
            }
        }
    }
}

@Composable
private fun welcomeContentTransition(): MochiBlurTransition {
    val reduceMotion = rememberKkReduceMotion()
    return if (reduceMotion || !LocalKkEffectsEnabled.current) {
        MochiBlurTransitions.Replace.copy(enter = snap(), exit = snap())
    } else {
        MochiBlurTransitions.Replace
    }
}

private data class WelcomeRecommendations(
    val entries: List<CardIndexEntry>,
    val loading: Boolean,
    val error: String?,
)

/** 小组件全部关掉时，用标准单行卡片打开管理面板。 */
@Composable
private fun AddWidgetRow(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.chat_widgets_add)
    MochiListCard(modifier) {
        MochiListRow(
            title = label,
            onClick = onClick,
            leading = { Icon(add, null, Modifier.size(24.dp), tint = MochiTheme.colorScheme.onSurfaceVariant) },
            leadingStyle = MochiListLeadingStyle.Symbol,
            chevron = true,
        )
    }
}

@Composable
private fun WelcomeRecommendedTools(
    entries: List<CardIndexEntry>,
    locales: List<String>,
    opening: String?,
    headerIcons: Map<String, String>,
    interactive: Boolean,
    onOpen: (CardIndexEntry) -> Unit,
) {
    // The crossfade owns changing height; rows share Mochi's real list interaction.
    MochiListCard(animateHeight = false) {
        entries.forEach { entry ->
            val clickable = interactive && opening == null
            MochiListRow(
                title = entry.toolTitle(locales),
                subtitle = entry.toolDescription(locales).ifBlank { entry.toolCategory().title },
                onClick = if (clickable) ({ onOpen(entry) }) else null,
                enabled = interactive && opening == null,
                leading = {
                    ToolEntryIcon(entry, headerIcons[entry.name], 24.dp, MochiTheme.colorScheme.onSurfaceVariant)
                },
                leadingStyle = MochiListLeadingStyle.Symbol,
                loading = opening == entry.name,
                chevron = opening != entry.name,
            )
        }
    }
}
