package heizige.kk.khatkit.app.feature.settings

import heizige.kk.khatkit.app.core.ui.components.ui.settingAnchor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import heizige.kk.khatkit.app.core.ui.components.ui.CardGroup
import heizige.kk.khatkit.app.core.ui.components.ui.LocalSettingFocusKey
import heizige.kk.khatkit.app.core.ui.components.ui.kkSettingFocusHighlight
import heizige.kk.khatkit.app.core.ui.components.ui.sliderItem
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.components.ui.SwitchSetting
import heizige.kk.khatkit.app.core.ui.components.ui.settingItem
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.core.util.plus
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

@Composable
fun SettingPreferencesUIMessagePage(vm: SettingViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var displaySetting by remember(settings) { mutableStateOf(settings.displaySetting) }

    fun updateDisplaySetting(setting: DisplaySetting) {
        displaySetting = setting
        vm.updateSettings(settings.copy(displaySetting = setting))
    }

    val percentSuffix = stringResource(R.string.setting_unit_percent)
    val listState = rememberLazyListState()

    MochiSettingsPageScaffold(
        title = stringResource(R.string.setting_page_preferences_ui_message),
        largeTitle = false,
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(listState),
    ) { contentPadding ->
        val focusKey = LocalSettingFocusKey.current
        val previewAnchor = settingAnchor(R.string.setting_display_page_show_thinking_content_title)
        val collapseAnchor = settingAnchor(R.string.setting_display_page_auto_collapse_thinking_title)
        LaunchedEffect(focusKey) {
            if (focusKey != null) {
                listState.scrollToItem(if (focusKey == previewAnchor || focusKey == collapseAnchor) 0 else 1)
            }
        }
        LazyColumn(
            state = listState,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding + PaddingValues(
                start = 8.dp,
                top = PageMetrics.TopContentPadding,
                end = 8.dp,
                bottom = 8.dp + PageMetrics.BottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item("thinking-content") {
                MochiListSection(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    header = stringResource(R.string.reasoning_display_section),
                    footer = stringResource(R.string.reasoning_display_footer),
                ) {
                    MochiListRow(
                        title = stringResource(R.string.setting_display_page_show_thinking_content_title),
                        subtitle = stringResource(R.string.reasoning_display_preview_desc),
                        modifier = thinkingSettingFocus(focusKey == previewAnchor),
                        onClick = {
                            updateDisplaySetting(displaySetting.copy(showThinkingContent = !displaySetting.showThinkingContent))
                        },
                        trailing = {
                            MochiSwitch(
                                checked = displaySetting.showThinkingContent,
                                onCheckedChange = {
                                    updateDisplaySetting(displaySetting.copy(showThinkingContent = it))
                                },
                            )
                        },
                    )
                    MochiListRow(
                        title = stringResource(R.string.setting_display_page_auto_collapse_thinking_title),
                        subtitle = stringResource(R.string.reasoning_display_collapse_desc),
                        modifier = thinkingSettingFocus(focusKey == collapseAnchor),
                        onClick = {
                            updateDisplaySetting(displaySetting.copy(autoCloseThinking = !displaySetting.autoCloseThinking))
                        },
                        trailing = {
                            MochiSwitch(
                                checked = displaySetting.autoCloseThinking,
                                onCheckedChange = {
                                    updateDisplaySetting(displaySetting.copy(autoCloseThinking = it))
                                },
                            )
                        },
                    )
                }
            }
            item("message-appearance") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    // 这里原有的 `show_user_avatar_title`（显示用户头像）与
                    // `chat_list_model_icon_title`（模型图标）两个开关已删：消息气泡旁的头像
                    // 整体删除（AI 头像只在顶栏保留一处），`showUserAvatar` / `showModelIcon`
                    // 再没有消费方，留着就是无效死开关。**持久化字段本身保留**
                    // （SettingsRepository 不动），旧数据与导入导出不受影响。
                    //
                    // `show_assistant_bubble`（显示助手消息气泡）**保留**，且消费方回来了
                    // （ChatMessage / ConversationExport 一起判定）。默认 true，老安装里
                    // 落盘的显式 false 由 PreferenceStoreV6Migration 一次性翻正。
                    settingItem(
                        SwitchSetting(
                            R.string.setting_display_page_show_assistant_bubble_title,
                            null,
                            checked = displaySetting.showAssistantBubble,
                            onCheckedChange = { updateDisplaySetting(displaySetting.copy(showAssistantBubble = it)) },
                        ),
                        anchor = settingAnchor(R.string.setting_display_page_show_assistant_bubble_title),
                    )
                    settingItem(
                        SwitchSetting(
                            R.string.setting_display_page_split_assistant_bubble_title,
                            R.string.setting_display_page_split_assistant_bubble_desc,
                            checked = displaySetting.splitAssistantBubbleByParagraph,
                            onCheckedChange = {
                                updateDisplaySetting(displaySetting.copy(splitAssistantBubbleByParagraph = it))
                            },
                            enabled = displaySetting.showAssistantBubble,
                        ),
                        anchor = settingAnchor(R.string.setting_display_page_split_assistant_bubble_title),
                    )
                    sliderItem(
                        title = { stringResource(R.string.setting_display_page_bubble_opacity_title) },
                        value = displaySetting.bubbleOpacity,
                        onValueChange = { updateDisplaySetting(displaySetting.copy(bubbleOpacity = it)) },
                        valueRange = 0.1f..1.0f,
                        defaultValue = 1.0f,
                        steps = 8,
                        displayScale = 100f,
                        suffix = percentSuffix,
                        anchor = settingAnchor(R.string.setting_display_page_bubble_opacity_title),
                    )
                    settingItem(
                        SwitchSetting(
                            R.string.setting_display_page_show_model_name_title,
                            null,
                            checked = displaySetting.showModelName,
                            onCheckedChange = { updateDisplaySetting(displaySetting.copy(showModelName = it)) },
                        ),
                        anchor = settingAnchor(R.string.setting_display_page_show_model_name_title),
                    )
                    settingItem(
                        SwitchSetting(
                            R.string.setting_display_page_show_datetime_in_message_title,
                            null,
                            checked = displaySetting.showDateTimeInMessage,
                            onCheckedChange = { updateDisplaySetting(displaySetting.copy(showDateTimeInMessage = it)) },
                        ),
                        anchor = settingAnchor(R.string.setting_display_page_show_datetime_in_message_title),
                    )
                    settingItem(
                        SwitchSetting(
                            R.string.setting_display_page_show_token_usage_title,
                            null,
                            checked = displaySetting.showTokenUsage,
                            onCheckedChange = { updateDisplaySetting(displaySetting.copy(showTokenUsage = it)) },
                        ),
                        anchor = settingAnchor(R.string.setting_display_page_show_token_usage_title),
                    )
                    settingItem(
                        SwitchSetting(
                            R.string.setting_display_page_enable_latex_rendering_title,
                            null,
                            checked = displaySetting.enableLatexRendering,
                            onCheckedChange = { updateDisplaySetting(displaySetting.copy(enableLatexRendering = it)) },
                        ),
                        anchor = settingAnchor(R.string.setting_display_page_enable_latex_rendering_title),
                    )
                }
            }
        }
    }
}

@Composable
private fun thinkingSettingFocus(focused: Boolean): Modifier = if (focused) {
    Modifier.kkSettingFocusHighlight(
        focused = true,
        color = MochiTheme.colorScheme.primary,
        shape = MochiRoundedRectangle(MochiListDefaults.SectionCorner),
    )
} else {
    Modifier
}
