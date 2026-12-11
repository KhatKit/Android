package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.feature.assistant.components.ai.ExtensionEmptyState
import heizige.kk.khatkit.app.feature.assistant.components.ai.extensionActionSection
import heizige.kk.khatkit.app.feature.assistant.components.ai.lorebooksSection
import heizige.kk.khatkit.app.feature.assistant.components.ai.modeInjectionsSection
import heizige.kk.khatkit.app.feature.assistant.components.ai.quickMessagesSection
import heizige.kk.khatkit.app.feature.assistant.components.ai.skillsSection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.LocalMochiListItemSpacing
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiDefaults

/** 分组之间的间距；mochiListSection 的行要跨过这段间距连成一张卡片，同值提供给 LocalMochiListItemSpacing */
private val ExtensionsSectionSpacing = 16.dp

@Composable
fun AssistantExtensionsPage(id: String) {
    val vm: AssistantDetailViewModel = hiltViewModel<AssistantDetailViewModel, AssistantDetailViewModel.Factory>(key = "assistant-$id", creationCallback = { it.create(id) })
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val skills by vm.skills.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 4) { 5 }
    val tabTitles = listOf(
        stringResource(R.string.assistant_extensions_page_tab_quick_messages),
        stringResource(R.string.assistant_extensions_page_tab_mode_injections),
        stringResource(R.string.assistant_extensions_page_tab_lorebooks),
        stringResource(R.string.assistant_extensions_page_tab_skills),
        stringResource(R.string.assistant_capabilities),
    )
    val gotoExtensions = stringResource(R.string.assistant_extensions_page_goto_extensions)
    val gotoPrompts = stringResource(R.string.assistant_extensions_page_goto_prompts)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MochiDefaults.groupedBackground()),
    ) {
        MochiTitleBar(
            title = stringResource(R.string.assistant_extensions_page_title),
            navigationIcon = {
                MochiBackButton(onClick = { navController.popBackStack() })
            },
            backgroundProgress = { 0f },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            MochiChipGroup(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
                bleed = 16.dp,
            ) {
                tabTitles.forEachIndexed { index, title ->
                    MochiChip(
                        label = title,
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                    )
                }
            }
            // The pager receives the remaining viewport; each tab owns its vertical list.
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                when (page) {
                    4 -> AssistantCapabilitiesTab(vm, id)
                    0 -> {
                        if (settings.quickMessages.isEmpty()) {
                            ExtensionEmptyState(
                                message = stringResource(R.string.assistant_extensions_page_empty_quick_messages),
                                buttonText = gotoExtensions,
                                onAction = { navController.navigate(Screen.QuickMessages) },
                            )
                        } else {
                            ExtensionTabList {
                                quickMessagesSection(
                                    quickMessages = settings.quickMessages,
                                    selectedIds = assistant.quickMessageIds,
                                    onToggle = { quickMessageId, checked ->
                                        val newIds = if (checked) assistant.quickMessageIds + quickMessageId
                                        else assistant.quickMessageIds - quickMessageId
                                        vm.update(assistant.copy(quickMessageIds = newIds))
                                    },
                                )
                                extensionActionSection("goto", gotoExtensions) {
                                    navController.navigate(Screen.QuickMessages)
                                }
                            }
                        }
                    }

                    1 -> {
                        if (settings.modeInjections.isEmpty()) {
                            ExtensionEmptyState(
                                message = stringResource(R.string.assistant_extensions_page_empty_mode_injections),
                                buttonText = gotoPrompts,
                                onAction = { navController.navigate(Screen.Prompts) },
                            )
                        } else {
                            ExtensionTabList {
                                modeInjectionsSection(
                                    modeInjections = settings.modeInjections,
                                    selectedIds = assistant.modeInjectionIds,
                                    onToggle = { injId, checked ->
                                        val newIds = if (checked) assistant.modeInjectionIds + injId
                                        else assistant.modeInjectionIds - injId
                                        vm.update(assistant.copy(modeInjectionIds = newIds))
                                    },
                                )
                                extensionActionSection("goto", gotoPrompts) {
                                    navController.navigate(Screen.Prompts)
                                }
                            }
                        }
                    }

                    2 -> {
                        if (settings.lorebooks.isEmpty()) {
                            ExtensionEmptyState(
                                message = stringResource(R.string.assistant_extensions_page_empty_lorebooks),
                                buttonText = gotoPrompts,
                                onAction = { navController.navigate(Screen.Prompts) },
                            )
                        } else {
                            ExtensionTabList {
                                lorebooksSection(
                                    lorebooks = settings.lorebooks,
                                    selectedIds = assistant.lorebookIds,
                                    onToggle = { injId, checked ->
                                        val newIds = if (checked) assistant.lorebookIds + injId
                                        else assistant.lorebookIds - injId
                                        vm.update(assistant.copy(lorebookIds = newIds))
                                    },
                                )
                                extensionActionSection("goto", gotoPrompts) {
                                    navController.navigate(Screen.Prompts)
                                }
                            }
                        }
                    }

                    3 -> {
                        if (skills.isEmpty()) {
                            ExtensionEmptyState(
                                message = stringResource(R.string.assistant_extensions_page_empty_skills),
                                buttonText = gotoExtensions,
                                onAction = { navController.navigate(Screen.Skills) },
                            )
                        } else {
                            ExtensionTabList {
                                skillsSection(
                                    skills = skills,
                                    enabledSkills = assistant.enabledSkills,
                                    onToggle = { name, checked ->
                                        val newSkills = if (checked) assistant.enabledSkills + name
                                        else assistant.enabledSkills - name
                                        vm.update(assistant.copy(enabledSkills = newSkills))
                                    },
                                )
                                extensionActionSection("goto", gotoExtensions) {
                                    navController.navigate(Screen.Skills)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 标签页内部列表与父页面的内容边缘对齐，分组间距保持 Mochi 列表规则。 */
@Composable
private fun ExtensionTabList(content: LazyListScope.() -> Unit) {
    CompositionLocalProvider(LocalMochiListItemSpacing provides ExtensionsSectionSpacing) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = PageMetrics.TopContentPadding,
                bottom = PageMetrics.BottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(ExtensionsSectionSpacing),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            content = content,
        )
    }
}
