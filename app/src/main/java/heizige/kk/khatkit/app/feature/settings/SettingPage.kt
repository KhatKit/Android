package heizige.kk.khatkit.app.feature.settings

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.ui.platform.LocalResources
import heizige.kk.khatkit.app.feature.settings.data.SettingLeafEntries
import heizige.kk.khatkit.app.core.ui.components.ui.InlineCardGroup
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkCard
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import android.content.ActivityNotFoundException
import android.content.Intent
import heizige.kk.khatkit.uikit.mochi.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.core.ui.components.ui.SettingFocusController
import heizige.kk.khatkit.app.navigation.ScreenRoutes
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.isNotConfigured
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.ui.components.ui.CardGroup
import heizige.kk.khatkit.app.core.ui.icons.social.TencentQQIcon
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.Navigator
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.core.util.joinQQGroup
import heizige.kk.khatkit.app.core.util.openUrl
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import heizige.kk.khatkit.app.core.util.writeClipboardText
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.rememberKkSearchBarState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.icons.media.addPhotoAlternate
import heizige.kk.khatkit.app.core.ui.icons.ai.autoAwesome
import heizige.kk.khatkit.app.core.ui.icons.settings.barChart
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.utility.book2
import heizige.kk.khatkit.app.core.ui.icons.utility.campaign
import heizige.kk.khatkit.app.core.ui.icons.settings.memory
import heizige.kk.khatkit.app.core.ui.icons.utility.celebration
import heizige.kk.khatkit.app.core.ui.icons.settings.database
import heizige.kk.khatkit.app.core.ui.icons.utility.dns
import heizige.kk.khatkit.app.core.ui.icons.settings.favorite
import heizige.kk.khatkit.app.core.ui.icons.chat.groups
import heizige.kk.khatkit.app.core.ui.icons.settings.language
import heizige.kk.khatkit.app.core.ui.icons.settings.notifications
import heizige.kk.khatkit.app.core.ui.icons.settings.palette
import heizige.kk.khatkit.app.core.ui.icons.ai.psychology
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import heizige.kk.khatkit.app.core.ui.icons.settings.settings as settingsIcon
import heizige.kk.khatkit.app.core.ui.icons.social.share as shareIcon
import heizige.kk.khatkit.app.core.ui.icons.files.shelves
import heizige.kk.khatkit.app.core.ui.icons.utility.travelExplore
import heizige.kk.khatkit.app.core.ui.icons.utility.verifiedUser
import heizige.kk.khatkit.app.core.ui.icons.utility.warning
import heizige.kk.khatkit.app.core.ui.icons.settings.wavingHand
import heizige.kk.khatkit.app.core.ui.icons.files.inventory2
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet



@Composable
fun SettingPage(vm: SettingViewModel = hiltViewModel()) {
    val gridState = rememberLazyGridState()
    val navController = LocalNavController.current
    // 设置里的子页一律普通压栈（侧滑推入），不再用共享元素整页形变：
    // 这里都是一层层的同类设置列表，没有「从卡片长成页面」的物体可跟，
    // 形变反而让每层进入的动效都不一样（设置→界面是形变、界面→主题是侧推）。
    val settings by vm.settings.collectAsStateWithLifecycle()
    val filesManager: FilesManager = rememberAppEntryPoint().filesManager()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchBarState = rememberKkSearchBarState(searchQuery, onQueryChange = { searchQuery = it })
    val searchEntries = rememberSettingSearchEntries()
    // 设置页里搜的是**最小选项**，不只是二级页入口：搜索框下面同时给页面级与选项级结果
    // （「显示时间」这种开关也能直接搜到并跳过去定位）。页面级在前，口径见 filteredSettingResults。
    val searchLeafEntries = SettingLeafEntries.entries()
    val filteredSearchEntries = remember(searchQuery, searchEntries, searchLeafEntries) {
        filteredSettingResults(searchQuery, searchEntries, searchLeafEntries)
    }

    MochiSettingsPageScaffold(
        title = stringResource(R.string.settings),
        titleProgress = { 1f },
        scrollUnderTopBar = true,
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(gridState),
    ) { innerPadding ->
        SettingsGroupGrid(innerPadding, gridState) {
            item("settingsSearch", span = { GridItemSpan(maxLineSpan) }) {
                KkSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    state = searchBarState,
                    placeholder = stringResource(R.string.search_picker_title),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (searchQuery.isNotBlank()) {
                item("settingsSearchResults", span = { GridItemSpan(maxLineSpan) }) {
                    CardGroup(
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        filteredSearchEntries.forEach { entry ->
                            item(
                                onClick = {
                                    entry.anchor?.let { anchor ->
                                        SettingFocusController.request(
                                            route = ScreenRoutes.routeOf(entry.destination),
                                            anchor = anchor,
                                        )
                                    }
                                    navController.navigate(entry.destination)
                                },
                                chevron = true,
                                leadingContent = {
                                    Icon(
                                        imageVector = entry.icon,
                                        contentDescription = null,
                                    )
                                },
                                supportingContent = entry.supportingLine()
                                    ?.let { line -> { Text(line) } },
                                headlineContent = { Text(entry.title) },
                            )
                        }
                    }
                }
            } else {
            if (settings.isNotConfigured()) {
                item("providerWarning", span = { GridItemSpan(maxLineSpan) }) {
                    ProviderConfigWarningCard(navController)
                }
            }

            item("themeMode") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.setting_page_preferences_ui)) },
                ) {
                    // 颜色模式原先在这一格（Select 三选），按外观归属迁进「设置 → 主题」
                    // （`SettingPreferencesThemePage.kt` 首组）。原先主题还分「主题管理 / 主题偏好
                    // 设置」两个子页，两页前两组逐字重复，已合并成一页（自定义主题管理并入
                    // 主题偏好设置页），这里直达该页，不再有 hub。
                    // 「界面偏好设置」对外收成一行，四个子项（主题 / 消息显示 / 字体 / 代码块）
                    // 移进二级页 `SettingPreferencesUIPage.kt`。组标题保留（与其余各组的灰色
                    // 小标题对齐），行内 headline 仍用同名键 —— 组标签与行标题同名是有意的：
                    // 少一行标题会让这一组在列表里没有归属标签，与其它组不齐。
                    item(
                        onClick = { navController.navigate(Screen.SettingPreferencesUI) },
                        chevron = true,
                        leadingContent = { Icon(palette, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_preferences_ui_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_preferences_ui)) },
                    )
                }
            }

            item("preferences") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.setting_page_preferences)) },
                ) {
                    // 「偏好设置」hub 页已取消：原 hub 的子项平铺到这里，点击直达各自二级页。
                    // 其中「界面偏好设置」已升为上面的首组（主题 / 消息显示 / 字体 / 代码块），
                    // 故本组只剩 通知 / 常规 / 网络 / 权限。
                    item(
                        onClick = { navController.navigate(Screen.SettingPreferencesNotification) },
                        chevron = true,
                        leadingContent = { Icon(notifications, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_preferences_notification_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_preferences_notification)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingPreferencesGeneral) },
                        chevron = true,
                        leadingContent = { Icon(settingsIcon, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_preferences_general_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_preferences_general)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingPreferencesNetwork) },
                        chevron = true,
                        leadingContent = { Icon(language, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_preferences_network_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_preferences_network)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingPermissions) },
                        chevron = true,
                        leadingContent = { Icon(verifiedUser, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_permissions_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_permissions)) },
                    )
                }
            }

            item("generalSettings") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.setting_page_general_settings)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.Assistant) },
                        chevron = true,
                        leadingContent = { Icon(search, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_assistant_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_assistant)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Extensions) },
                        chevron = true,
                        leadingContent = { Icon(inventory2, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_extensions_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_extensions)) },
                    )
                }
            }

            item("modelServices") {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.setting_page_model_and_services)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.SettingModels) },
                        chevron = true,
                        leadingContent = { Icon(autoAwesome, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_default_model_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_default_model)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingProvider) },
                        chevron = true,
                        leadingContent = { Icon(psychology, null) },
                        headlineContent = { Text(stringResource(R.string.setting_page_providers)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingSearch) },
                        chevron = true,
                        leadingContent = { Icon(travelExplore, null) },
                        headlineContent = { Text(stringResource(R.string.setting_page_search_service)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingSpeech) },
                        chevron = true,
                        leadingContent = { Icon(campaign, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_tts_service_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_tts_service)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingMcp) },
                        chevron = true,
                        leadingContent = { Icon(dns, null) },
                        headlineContent = { Text(stringResource(R.string.setting_page_mcp)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.TraceAudit) },
                        chevron = true,
                        leadingContent = { Icon(bolt, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_trace_audit_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_trace_audit)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.ExploreMarket) },
                        chevron = true,
                        leadingContent = { Icon(inventory2, null) },
                        supportingContent = { Text(stringResource(R.string.setting_market_desc)) },
                        headlineContent = { Text(stringResource(R.string.explore_market_title)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingTriggers) },
                        chevron = true,
                        leadingContent = { Icon(bolt, null) },
                        supportingContent = { Text(stringResource(R.string.setting_triggers_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_triggers_title)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingWeb) },
                        chevron = true,
                        leadingContent = { Icon(dns, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_web_server_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_web_server)) },
                    )
                }
            }

            item("dataSettings") {
                val storageState by produceState(-1 to 0L) {
                    value = filesManager.countChatFiles()
                }
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.setting_page_data_settings)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.Backup) },
                        chevron = true,
                        leadingContent = { Icon(database, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_data_backup_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_data_backup)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingFiles) },
                        chevron = true,
                        leadingContent = { Icon(addPhotoAlternate, null) },
                        supportingContent = {
                            if (storageState.first == -1) {
                                Text(stringResource(R.string.calculating))
                            } else {
                                Text(
                                    stringResource(
                                        R.string.setting_page_chat_storage_desc,
                                        storageState.first,
                                        storageState.second / 1024 / 1024.0
                                    )
                                )
                            }
                        },
                        headlineContent = { Text(stringResource(R.string.setting_page_chat_storage)) },
                    )
                    // 记忆入口从聊天抽屉搬到这里：先选角色，再进该角色的记忆面板。
                    item(
                        onClick = { navController.navigate(Screen.SettingMemory) },
                        chevron = true,
                        leadingContent = { Icon(memory, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_memory_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_memory)) },
                    )
                }
            }

            item("aboutSettings") {
                val context = LocalContext.current
                val resources = LocalResources.current
                val shareText = stringResource(R.string.setting_page_share_text)
                val share = stringResource(R.string.setting_page_share)
                val noShareApp = stringResource(R.string.setting_page_no_share_app)
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = { Text(stringResource(R.string.setting_page_about)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.SettingAbout) },
                        chevron = true,
                        leadingContent = { Icon(celebration, null) },
                        trailingContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // U7b-2d：宿主接收 sheetState，显隐与退出动画都交给 MochiSheet。
                                val qqGroupSheet = rememberMochiSheetState()
                                MochiIconButton(
                                    onClick = { qqGroupSheet.show() },
                                    shapes = IconButtonDefaults.shapes(),
                                ) {
                                    Icon(
                                        imageVector = TencentQQIcon,
                                        contentDescription = stringResource(R.string.setting_qq_a11y),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                QQGroupBottomSheet(
                                    sheetState = qqGroupSheet,
                                    onDismiss = { qqGroupSheet.hide() },
                                )
                            }
                        },
                        headlineContent = { Text(stringResource(R.string.setting_page_about)) },
                    )
                    item(
                        onClick = {
                            val docUrl = if (resources.configuration.locales[0].language == "zh") {
                                "https://docs.rikka-ai.com/zh/introduction"
                            } else {
                                "https://docs.rikka-ai.com/introduction"
                            }
                            context.openUrl(docUrl)
                        },
                        leadingContent = { Icon(book2, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_documentation_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_documentation)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Stats) },
                        chevron = true,
                        leadingContent = { Icon(barChart, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_stats_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_stats)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Log) },
                        chevron = true,
                        leadingContent = { Icon(shelves, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_request_logs_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_request_logs)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingDonate) },
                        chevron = true,
                        leadingContent = { Icon(favorite, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_donate_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_donate)) },
                    )
                    item(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND)
                            intent.type = "text/plain"
                            intent.putExtra(Intent.EXTRA_TEXT, shareText)
                            try {
                                context.startActivity(Intent.createChooser(intent, share))
                            } catch (e: ActivityNotFoundException) {
                                Toast.show(noShareApp, isError = true)
                            }
                        },
                        leadingContent = { Icon(shareIcon, null) },
                        supportingContent = { Text(stringResource(R.string.setting_page_share_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_share)) },
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun SettingsGroupGrid(insets: PaddingValues, state: LazyGridState, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (maxWidth >= 840.dp) 2 else 1),
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = insets + PaddingValues(
                start = 8.dp, end = 8.dp, top = PageMetrics.TopContentPadding,
                bottom = 8.dp + PageMetrics.BottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        )
    }
}

@Composable
internal fun ProviderConfigWarningCard(navController: Navigator) {
    KkCard(
        modifier = Modifier.padding(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            MochiOptionItem(
                onClick = {},
                backgroundColor = Color.Transparent,
                leadingContent = {
                    Icon(warning, null)
                },
                titleContent = { Text(stringResource(R.string.setting_page_config_api_title)) },
            )

            MochiTextButton(
                onClick = {
                    navController.navigate(Screen.SettingProvider)
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.setting_page_config))
            }
        }
    }
}

private data class QQGroup(
    @androidx.annotation.StringRes val name: Int,
    val key: String? = null,
    val number: String? = null,
    val icon: @Composable () -> ImageVector = { TencentQQIcon },
)

private val QQ_GROUPS = listOf(
    QQGroup(R.string.setting_qq_group, number = "186172128"),
)

@Composable
internal fun QQGroupBottomSheet(
    sheetState: MochiSheetState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    PrimaryBottomSheet(
        state = sheetState,
        title = stringResource(R.string.setting_join_group),
        imageVector = groups,
        onDismiss = onDismiss,
    ) { dismiss ->
        InlineCardGroup(
            modifier = Modifier
                .fillMaxWidth(),
        ) {
            val cards = heizige.kk.khatkit.app.core.ui.theme.listCardStyle()
            QQ_GROUPS.forEachIndexed { index, group ->
                MochiOptionItem(
                    shape = cards.indexedShape(index, QQ_GROUPS.size),
                    onClick = {
                        if (group.number != null) {
                            if (context.writeClipboardText(group.number)) Toast.show(resources.getString(R.string.setting_group_copied))
                        } else {
                            context.joinQQGroup(group.key)
                        }
                        dismiss()
                    },
                    leadingContent = {
                        Icon(
                            imageVector = group.icon(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    },
                    titleContent = { Text(stringResource(group.name)) },
                    supportingContent = group.number?.let { number ->
                        { Text(number) }
                    },
                )
            }
        }
    }
}
