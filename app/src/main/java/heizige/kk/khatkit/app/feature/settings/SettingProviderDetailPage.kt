package heizige.kk.khatkit.app.feature.settings

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import heizige.kk.khatkit.app.core.ui.shell.MochiNavPages
import heizige.kk.khatkit.app.core.ui.shell.MochiNavPageReselectHandler
import heizige.kk.khatkit.app.core.ui.shell.rememberMochiNavPagesState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingToolbarDefaults.ScreenOffset
import androidx.compose.material3.FloatingToolbarDefaults.floatingToolbarVerticalNestedScroll
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import heizige.kk.khatkit.uikit.mochi.KkOptionSwitch
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import androidx.compose.material3.Text
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.basic.MochiBarIconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFilter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.ai.provider.BuiltInTools
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.provider.TextGenerationParams
import heizige.kk.khatkit.ai.registry.ModelRegistry
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ai.ModelAbilityTag
import heizige.kk.khatkit.app.core.ui.components.ai.ModelModalityTag
import heizige.kk.khatkit.app.core.ui.components.ai.ModelSelector
import heizige.kk.khatkit.app.core.ui.components.ai.ModelTypeTag
import heizige.kk.khatkit.app.core.ui.components.ai.ProviderBalanceText
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.feature.settings.components.ui.ShareSheet
import heizige.kk.khatkit.app.core.ui.components.ui.SiliconFlowPowerByIcon
import heizige.kk.khatkit.app.core.ui.components.ui.Tag
import heizige.kk.khatkit.app.core.ui.components.ui.TagType
import heizige.kk.khatkit.app.feature.settings.components.ui.rememberShareSheetState
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.hooks.useEditState
import heizige.kk.khatkit.app.core.ui.components.ai.CustomBodies
import heizige.kk.khatkit.app.core.ui.components.ai.CustomHeaders
import heizige.kk.khatkit.app.feature.settings.data.oauth.ProviderAccountManager
import heizige.kk.khatkit.app.feature.settings.components.ProviderAccountSection
import heizige.kk.khatkit.app.feature.settings.components.ProviderConfigure
import heizige.kk.khatkit.app.feature.settings.components.ProviderConnectionTester
import heizige.kk.khatkit.app.feature.settings.components.SettingProviderBalanceOption
import heizige.kk.khatkit.app.feature.settings.helper.isUsingDefaultBaseUrl
import heizige.kk.khatkit.app.feature.settings.helper.resetBaseUrlToDefault
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.core.ui.theme.extendColors
import heizige.kk.khatkit.app.core.util.UiState
import heizige.kk.khatkit.app.core.util.plus
import ui.feice.mochi.theme.LocalMochiContentMaxWidth
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.utility.build
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.files.package2
import heizige.kk.khatkit.app.core.ui.icons.social.share
import heizige.kk.khatkit.app.core.ui.icons.utility.sync
import heizige.kk.khatkit.uikit.mochi.KkMultiChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.SegmentedItem
import heizige.kk.khatkit.uikit.mochi.KkSingleChoiceSegmentedRow
import heizige.kk.khatkit.app.feature.settings.provider.ModelList
import heizige.kk.khatkit.app.core.ui.shell.MochiPageScaffold
import heizige.kk.khatkit.app.core.ui.shell.LocalKkPageContentPadding
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import heizige.kk.khatkit.app.core.ui.shell.MochiNavBottomBar
import heizige.kk.khatkit.app.core.ui.shell.MochiNavTab
import heizige.kk.khatkit.app.feature.settings.components.ProviderSectionGap
import heizige.kk.khatkit.app.core.ui.icons.settings.tune
import heizige.kk.khatkit.app.core.ui.icons.settings.vpnKey
import androidx.compose.foundation.layout.ColumnScope
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun SettingProviderDetailPage(id: Uuid, vm: SettingViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val provider = settings.providers.find { it.id == id } ?: return

    val onEdit = { newProvider: ProviderSetting ->
        val newSettings = settings.copy(
            providers = settings.providers.map {
                if (newProvider.id == it.id) {
                    newProvider
                } else {
                    it
                }
            }
        )
        vm.updateSettings(newSettings)
    }
    val onDelete = {
        val newSettings = settings.copy(
            providers = settings.providers - provider
        )
        vm.updateSettings(newSettings)
        navController.popBackStack()
    }



    val navPages = rememberMochiNavPagesState(3)

    val context = LocalContext.current

    val settingProviderPageSaveSuccess = stringResource(R.string.setting_provider_page_save_success)

    MochiPageScaffold(
        contentMaxWidth = LocalMochiContentMaxWidth.current,
        scrollUnderTopBar = true,
        scrollEdgeProgress = navPages::scrollEdgeProgress,
        edgeFade = false,
        containerColor = CustomColors.pageContainerColor,
        topBar = {
            MochiTitleBar(
                navigationIcon = {
                    BackButton()
                },
                background = CustomColors.pageContainerColor,
                backdrop = LocalKkBarBackdrop.current,
                title = provider.name,
                backgroundProgress = navPages::scrollEdgeProgress,
                actions = {
                    val shareSheetState = rememberShareSheetState()
                    ShareSheet(shareSheetState)
                    MochiBarIconButton(
                        onClick = { shareSheetState.show(provider) },
                        navId = "share",
                        contentKey = "share",
                    ) {
                        Icon(share, contentDescription = stringResource(R.string.share))
                    }
                }
            )
        },
        rail = {
            // 标签顺序 = 分页顺序：左右滑和点标签切到的是同一页
            val tabs = listOf(
                vpnKey to stringResource(id = R.string.setting_provider_page_configuration),
                package2 to stringResource(id = R.string.setting_provider_page_models),
                tune to stringResource(R.string.setting_provider_page_advanced_settings),
            )
            MochiNavBottomBar(
                items = tabs.mapIndexed { index, (icon, label) ->
                    MochiNavTab(
                        selected = navPages.currentPage == index,
                        icon = icon,
                        label = label,
                        onClick = { navPages.select(index) },
                    )
                },
            )
        },
    ) { _ ->
        // 底栏浮在正文上：各页自己按 MochiTabScaffoldDefaults.contentBottomPadding() 在底部留白
        MochiNavPages(
            state = navPages,
            background = CustomColors.pageContainerColor,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (page) {
                0 -> {
                    SettingProviderConfigPage(
                        provider = provider,
                        accountManager = vm.providerAccountManager,
                        // 即改即存：编辑器里已经没有任何保存按钮，每次编辑都直接写进 Settings。
                        onEdit = onEdit,
                        onDelete = {
                            onDelete()
                        },
                        onCommitted = {
                            Toast.show(
                                settingProviderPageSaveSuccess,
                                isError = false
                            )
                        }
                    )
                }

                1 -> {
                    SettingProviderModelPage(
                        provider = provider,
                        onEdit = onEdit
                    )
                }
                2 -> SettingProviderAdvancedPage(provider = provider, onEdit = onEdit)
            }
        }
    }
}

@Composable
private fun SettingProviderAdvancedPage(
    provider: ProviderSetting,
    onEdit: (ProviderSetting) -> Unit,
) {
    ProviderPageColumn {
        CustomHeaders(
            headers = provider.customHeaders,
            onUpdate = { headers -> onEdit(provider.copyProvider(customHeaders = headers)) },
        )
    }
}

/**
 * 详情页每一页的滚动骨架：顶边贴着顶栏渐隐，分组之间 [ProviderSectionGap]，
 * 底部留出浮动底栏的高度（最后一组能滚到栏上面）。
 */
@Composable
private fun ProviderPageColumn(content: @Composable ColumnScope.() -> Unit) {
    val scrollState = rememberScrollState()
    MochiNavPageReselectHandler(MochiScrollEdgeDefaults.progress(scrollState)) {
        scrollState.animateScrollTo(0)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState, flingBehavior = MochiScrollDefaults.flingBehavior())
            .padding(start = 16.dp, top = LocalKkPageContentPadding.current.calculateTopPadding() + 16.dp, end = 16.dp)
            .padding(bottom = MochiTabScaffoldDefaults.contentBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(ProviderSectionGap),
        content = content,
    )
}

/**
 * 「已保存」提示的去抖窗口（毫秒）：即改即存下每次按键都会落库，提示要等输入停顿后
 * 才出现一次，避免变成「每敲一个字弹一次 toast」。
 */
private const val SAVE_FEEDBACK_DEBOUNCE_MS = 800L

@Composable
internal fun SettingProviderConfigPage(
    provider: ProviderSetting,
    onEdit: (ProviderSetting) -> Unit,
    onDelete: () -> Unit,
    /**
     * 「已保存」提示（即改即存）。逐次回调会变成每敲一个字弹一次，所以本页在
     * [SAVE_FEEDBACK_DEBOUNCE_MS] 的输入停顿后只回调一次。
     */
    onCommitted: (() -> Unit)? = null,
    /** OA-4：账号类提供商的登录/退出入口；非账号类型不需要，默认 null。 */
    accountManager: ProviderAccountManager? = null,
) {
    var internalProvider by remember(provider) { mutableStateOf(provider) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    // 每次编辑都立刻落库（见 [commit]）；这里只把「已落库」去抖成一次用户可见反馈。
    var commitCount by remember(provider.id) { mutableIntStateOf(0) }
    LaunchedEffect(commitCount) {
        if (commitCount == 0) return@LaunchedEffect
        delay(SAVE_FEEDBACK_DEBOUNCE_MS)
        onCommitted?.invoke()
    }

    /**
     * 即改即存：本地草稿与外部 Settings 一起更新。页面里**没有**「只有点保存才落库」的字段，
     * 也不存在「返回即丢」的字段（原来的显式保存按钮已删）。
     */
    fun commit(updated: ProviderSetting) {
        internalProvider = updated
        onEdit(updated)
        commitCount++
    }

    ProviderPageColumn {
        // 委托属性无法 smart cast：先取本地 val 再判类型。
        val currentProvider = internalProvider
        ProviderConfigure(
            provider = internalProvider,
            // 即改即存：文本字段（name / apiKey / baseUrl / chatCompletionsPath / responsesPath）
            // 每敲一次就落库；开关、分段选择、以及「更换提供商类型」都走同一个入口。
            onEdit = { commit(it) }
        )

        // OA-4：账号类提供商（ChatGPT / Grok）的账号区 —— 登录成功把凭据写回 ProviderSetting，
        // 运行期由 AccountCredentialProvider 读它并自动续期；退出即把 credential 置空。
        // 额度条：ai 侧还没有 ProviderQuota/QuotaQueryRunner（两个账号 Provider 的 getBalance 仍是 TODO），
        // 所以这里不传 quota，ProviderAccountSection 只在非 null 时画进度条。
        if (currentProvider is ProviderSetting.Account && accountManager != null) {
            ProviderAccountSection(
                provider = currentProvider,
                manager = accountManager,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (internalProvider is ProviderSetting.OpenAI) {
            SettingProviderBalanceOption(
                provider = internalProvider,
                balanceOption = internalProvider.balanceOption,
                balance = {
                    ProviderBalanceText(
                        providerSetting = currentProvider,
                        style = MochiTheme.textStyles.body,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        showRefresh = true,
                    )
                },
                onEdit = { commit(internalProvider.copyProvider(balanceOption = it)) }
            )
        }

        MochiListSection(header = stringResource(R.string.setting_provider_detail_page_tools)) {
            ProviderConnectionTester(
                internalProvider = internalProvider,
                trigger = { open ->
                    MochiListRow(
                        title = stringResource(R.string.setting_provider_page_test_connection),
                        subtitle = stringResource(R.string.setting_provider_detail_page_test_connection_desc),
                        onClick = open,
                        chevron = true,
                    )
                },
            )
            if (currentProvider !is ProviderSetting.Account) {
                MochiListRow(
                    title = stringResource(R.string.setting_model_page_reset_to_default),
                    subtitle = stringResource(R.string.setting_provider_detail_page_reset_base_url_desc),
                    // 立即落库：不再是「只改本地草稿」
                    onClick = { commit(internalProvider.resetBaseUrlToDefault()) },
                    enabled = !internalProvider.isUsingDefaultBaseUrl(),
                )
            }
        }

        if (!internalProvider.builtIn) {
            MochiListSection {
                MochiListButton(
                    text = stringResource(R.string.setting_page_search_delete_provider),
                    onClick = { showDeleteDialog = true },
                    destructive = true,
                    centered = true,
                )
            }
        }

        // 硅基流动图标
        if (provider is ProviderSetting.OpenAI && provider.baseUrl.contains("siliconflow.cn")) {
            SiliconFlowPowerByIcon(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 8.dp)
            )
        }
    }

    // Delete confirmation dialog
    if (showDeleteDialog) {
        AppDialog(
            onDismissRequest = { showDeleteDialog = false },
            destructive = true,
            title = {
                Text(stringResource(R.string.confirm_delete))
            },
            text = {
                Text(stringResource(R.string.setting_provider_page_delete_dialog_text))
            },
            dismissButton = {
                MochiTextButton(onClick = { showDeleteDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                MochiTextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        )
    }
}

@Composable
internal fun SettingProviderModelPage(
    provider: ProviderSetting,
    onEdit: (ProviderSetting) -> Unit
) {
    val listState = rememberLazyListState()
    MochiNavPageReselectHandler(MochiScrollEdgeDefaults.progress(listState)) {
        listState.animateScrollToItem(0)
    }
    ModelList(
        providerSetting = provider,
        lazyListState = listState,
        onUpdateProvider = onEdit
    )
}
