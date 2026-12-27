package heizige.kk.khatkit.app.feature.chat

import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.icons.navigation.refresh
import heizige.kk.khatkit.app.core.ui.icons.utility.check
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.feature.chat.data.ChatWelcomeState
import heizige.kk.khatkit.app.feature.chat.helper.ChatWelcomeManager
import heizige.kk.khatkit.card.CardStrings
import heizige.kk.khatkit.hub.LocaleMapResolver
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import heizige.kk.khatkit.uikit.mochi.LocalKkEffectsEnabled
import heizige.kk.khatkit.uikit.mochi.MochiTooltipIconButton
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import kotlinx.coroutines.awaitCancellation
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiLazySheetScaffold
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurTransition
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.content.MochiMorphIcon
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.scroll.mochiVelocityBlur
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.rememberMochiNavSettled
import ui.feice.mochi.theme.LocalMochiContentMaxWidth
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** An independent overlay: it never changes message-list keys or scroll indices. */
@Composable
internal fun ChatWelcomeHost(
    visible: Boolean,
    model: Model?,
    greetingName: String,
    inputBarHeight: Dp,
    topInset: Dp,
    listState: LazyListState,
    onConnectModel: () -> Unit,
    onDraft: (String) -> Unit,
    onPickDocument: () -> Unit,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier,
    welcome: (() -> ChatWelcomeManager)? = null,
) {
    MochiBlurVisibility(visible = visible, modifier = modifier) {
        val manager = welcome?.invoke()
        val configuration = LocalConfiguration.current
        val locales = remember(configuration) {
            (0 until configuration.locales.size()).map { configuration.locales[it].toLanguageTag() }
        }
        val state = manager?.state?.collectAsStateWithLifecycle()?.value
        val sheet = rememberMochiSheetState()
        var editing by rememberSaveable { mutableStateOf(false) }
        if (manager != null && state != null) {
            val revision by manager.catalogueRevision.collectAsStateWithLifecycle()
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val settled by rememberMochiNavSettled()
            LaunchedEffect(state.names.size) {
                if (state.names.size == 1) editing = false
            }
            LaunchedEffect(manager, visible, settled, lifecycle, revision, locales) {
                if (visible && settled) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    try {
                        manager.prepare(locales, revision)
                        awaitCancellation()
                    } finally {
                        manager.pause()
                    }
                }
            }
            WidgetOptions(sheet, manager, state, locales)
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val top = topInset + if (state == null) MochiListDefaults.RowPadding else MochiListDefaults.HeaderGap
            val bottom = inputBarHeight + MochiListDefaults.RowPadding
            val viewport = (maxHeight - top - bottom).coerceAtLeast(0.dp)
            val greeting = if (greetingName.isBlank()) stringResource(R.string.chat_welcome_greeting)
                else stringResource(R.string.chat_welcome_greeting_named, greetingName)
            val inset = if (state == null) 0.dp else MochiDefaults.PageHorizontalPadding
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = LocalMochiContentMaxWidth.current).fillMaxSize()
                    .mochiVelocityBlur(listState, enabled = !rememberKkReduceMotion()),
                contentPadding = PaddingValues(
                    start = inset, end = inset, top = top, bottom = bottom,
                ),
                verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                if (manager == null || state == null) {
                    item("welcome") {
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = viewport),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                Modifier.fillMaxWidth()
                                    .heightIn(min = (viewport - MochiButtonDefaults.Height -
                                        MochiListDefaults.SectionSpacing).coerceAtLeast(0.dp))
                                    .padding(MochiListDefaults.RowPadding),
                                verticalArrangement = Arrangement.spacedBy(MochiListDefaults.HeaderGap, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                MochiBlurText(
                                    text = greeting,
                                    style = MochiTheme.textStyles.largeTitle.copy(textAlign = TextAlign.Center),
                                    color = MochiTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    minFontScale = 0.75f,
                                    overflow = TextOverflow.Ellipsis,
                                    contentAlignment = Alignment.Center,
                                )
                                MochiBlurText(
                                    text = stringResource(R.string.chat_welcome_subtitle),
                                    style = MochiTheme.textStyles.subhead.copy(textAlign = TextAlign.Center),
                                    color = MochiTheme.colorScheme.onSurfaceVariant,
                                    contentAlignment = Alignment.Center,
                                )
                            }
                            WelcomeActions(model, onConnectModel, onDraft, onPickDocument, onPickImage)
                        }
                    }
                    return@LazyColumn
                }
                item("actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(MochiListDefaults.HeaderGap)) {
                        MochiBlurText(
                            text = greeting,
                            style = MochiTheme.textStyles.titleLarge,
                            color = MochiTheme.colorScheme.onSurface,
                            maxLines = 1,
                            minFontScale = 0.75f,
                            overflow = TextOverflow.Ellipsis,
                        )
                        WelcomeActions(model, onConnectModel, onDraft, onPickDocument, onPickImage)
                    }
                }
                item("widgets") {
                    Column {
                        val hasOptions = state.widgets.isNotEmpty() || state.terminalAvailable
                        val hasEnabled = state.names.size > 1
                        if (hasEnabled) {
                            WelcomeSection(
                                title = stringResource(R.string.chat_widgets),
                                icon = if (editing) check else edit,
                                action = stringResource(if (editing) R.string.chat_widgets_done else R.string.chat_widgets_edit),
                                onClick = { editing = !editing },
                            )
                            WelcomeWidgetBoard(state, locales, manager, editing)
                        }
                        if (!hasEnabled || editing) {
                            val nav = LocalKkNavController.current
                            MochiListCard(
                                Modifier.padding(top = if (hasEnabled) MochiListDefaults.HeaderGap else 0.dp),
                                animateHeight = false,
                            ) {
                                if (!hasEnabled) {
                                    MochiListRow(
                                        title = stringResource(R.string.explore_market_cards_page_title),
                                        leading = { MochiLucideIcon("layout-grid") },
                                        onClick = { nav?.navigate(Screen.ExploreCards()) },
                                        chevron = true,
                                    )
                                }
                                if (hasOptions) {
                                    MochiListRow(
                                        title = stringResource(R.string.chat_widgets_add),
                                        leading = { MochiLucideIcon("plus") },
                                        onClick = sheet::show,
                                        chevron = true,
                                    )
                                }
                            }
                        }
                    }
                }
                item("recommendations") {
                    WelcomeRecommendations(state, locales, manager::shuffle)
                }
            }
        }
    }
}

@Composable
private fun WidgetOptions(
    sheet: MochiSheetState,
    manager: ChatWelcomeManager,
    state: ChatWelcomeState,
    locales: List<String>,
) {
    MochiSheet(state = sheet) {
        MochiLazySheetScaffold(
            header = {
                MochiSheetHeader(
                    title = stringResource(R.string.chat_widgets_manage),
                    actions = {
                        MochiBarIconButton(onClick = sheet::hide) {
                            MochiLucideIcon("x", contentDescription = stringResource(R.string.khatkit_close))
                        }
                    },
                )
            },
        ) {
            mochiListSection(key = "widget_options") {
                rows(state.widgets, key = { "card:${it.card.manifest.name}" }) { widget ->
                    val manifest = widget.card.manifest
                    val strings = remember(manifest, locales) { CardStrings(manifest, locales) }
                    MochiListRow(
                        title = strings.widgetTitle,
                        subtitle = strings.description.takeIf { it.isNotBlank() },
                        onClick = { manager.setEnabled(manifest.name, !widget.enabled) },
                        trailing = {
                            KkSwitch(
                                checked = widget.enabled,
                                onCheckedChange = { manager.setEnabled(manifest.name, it) },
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
                            trailing = {
                                KkSwitch(checked = state.terminalEnabled, onCheckedChange = manager::setTerminalEnabled)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeRecommendations(state: ChatWelcomeState, locales: List<String>, onShuffle: () -> Unit) {
    val nav = LocalKkNavController.current
    Column {
        WelcomeSection(
            title = stringResource(R.string.chat_welcome_ideas),
            icon = refresh,
            action = stringResource(R.string.chat_welcome_shuffle),
            onClick = onShuffle,
            loading = state.loadingSuggestions,
        )
        val target = state.suggestions to (state.loadingSuggestions && state.suggestions.isEmpty())
        MochiBlurCrossfade(
            targetState = target,
            modifier = Modifier.fillMaxWidth(),
            transition = welcomeContentTransition(),
            contentAlignment = Alignment.TopStart,
        ) { displayed ->
            val (entries, loading) = displayed
            when {
                loading -> KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 2)
                entries.isEmpty() -> MochiEmptyState(title = stringResource(R.string.chat_welcome_no_recommended_cards))
                else -> MochiListCard(animateHeight = false) {
                    entries.forEach { entry ->
                        val local = state.widgets.find { it.card.manifest.name == entry.name }
                        val strings = local?.let { CardStrings(it.card.manifest, locales) }
                        val title = strings?.name ?: LocaleMapResolver.resolve(entry.displayName, locales)
                            .ifBlank { entry.name.replace('_', ' ') }
                        val description = strings?.description ?: LocaleMapResolver.resolve(entry.descriptionI18n, locales)
                            .ifBlank { entry.description }
                        MochiListRow(
                            title = title,
                            subtitle = description.takeUnless { it.isBlank() || it == title || it.startsWith("@string/") },
                            enabled = displayed == target,
                            chevron = true,
                            onClick = {
                                nav?.navigate(
                                    if (local != null) Screen.CardWidget(entry.name, title)
                                    else Screen.ExploreCardDetail(entry.name),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeActions(
    model: Model?,
    onConnectModel: () -> Unit,
    onDraft: (String) -> Unit,
    onPickDocument: () -> Unit,
    onPickImage: () -> Unit,
) {
    val documentDraft = stringResource(R.string.chat_welcome_document_draft)
    val imageDraft = stringResource(R.string.chat_welcome_image_draft)
    val writingDraft = stringResource(R.string.chat_welcome_writing_draft)
    val acceptsImages = model != null && Modality.IMAGE in model.inputModalities
    MochiChipGroup {
        if (model == null) {
            MochiChip(
                label = stringResource(R.string.chat_welcome_connect_model),
                selected = false,
                onClick = onConnectModel,
                modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
                leadingIcon = { MochiLucideIcon("sliders-horizontal", size = 17.dp) },
            )
        }
        MochiChip(
            label = stringResource(R.string.chat_welcome_document),
            selected = false,
            onClick = { onDraft(documentDraft); onPickDocument() },
            modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
            leadingIcon = { MochiLucideIcon("file-text", size = 17.dp) },
        )
        MochiChip(
            label = stringResource(
                if (acceptsImages) R.string.chat_welcome_image
                else R.string.chat_welcome_image_configure
            ),
            selected = false,
            onClick = {
                if (acceptsImages) { onDraft(imageDraft); onPickImage() }
                else onConnectModel()
            },
            modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
            leadingIcon = { MochiLucideIcon("image", size = 17.dp) },
        )
        MochiChip(
            label = stringResource(R.string.chat_welcome_writing),
            selected = false,
            onClick = { onDraft(writingDraft) },
            modifier = Modifier.heightIn(min = MochiButtonDefaults.BarItemSize),
            leadingIcon = { MochiLucideIcon("pencil", size = 17.dp) },
        )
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
        MochiListSectionHeader(title, Modifier.weight(1f))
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
