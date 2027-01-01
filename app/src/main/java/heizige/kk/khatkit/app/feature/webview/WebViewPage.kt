package heizige.kk.khatkit.app.feature.webview

import heizige.kk.khatkit.app.LocalPageRoute
import heizige.kk.khatkit.app.R
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupDropdownItem
import ui.feice.mochi.basic.MochiBarGroupItem
import heizige.kk.khatkit.app.core.ui.shell.LocalKkBarBackdrop
import heizige.kk.khatkit.uikit.mochi.LocalMochiScrollEdgeProgress
import ui.feice.mochi.basic.MochiItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import ui.feice.mochi.navigation.MochiTitleBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.webview.WEB_VIEW_BASE_URL
import heizige.kk.khatkit.app.core.ui.components.webview.WebView
import heizige.kk.khatkit.app.core.ui.components.webview.WebViewContentCache
import heizige.kk.khatkit.app.core.ui.components.webview.rememberWebViewState
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.theme.JetbrainsMono
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowForward
import heizige.kk.khatkit.app.core.ui.icons.utility.bugReport
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.app.core.ui.icons.social.public
import heizige.kk.khatkit.app.core.ui.icons.navigation.refresh
import heizige.kk.khatkit.app.core.ui.shell.MochiPageScaffold
import androidx.compose.runtime.DisposableEffect
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import ui.feice.mochi.basic.MochiBrowserView
import ui.feice.mochi.basic.rememberMochiBrowserState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.theme.MochiTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewPage(url: String, contentId: String) {
    if (url.isNotBlank()) {
        val browser = rememberMochiBrowserState(initialUrl = url)
        val nav = LocalNavController.current
        val route = LocalPageRoute.current
        val backToken = remember { Any() }
        DisposableEffect(browser.canGoBack) {
            if (browser.canGoBack)
                PageBackInterceptor.push(backToken, route) {
                    browser.goBack()
                    true
                }
            onDispose { PageBackInterceptor.pop(backToken) }
        }
        MochiBrowserView(
            state = browser,
            modifier = Modifier.fillMaxSize(),
            onClose = { nav.popBackStack() },
            behavior = LocalSettings.current.browserSetting.mochiBehavior(),
        )
        return
    }
    val context = LocalContext.current
    val state =
        if (url.isNotEmpty()) {
            rememberWebViewState(
                url = url,
                settings = {
                    builtInZoomControls = true
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                },
            )
        } else {
            val content = remember(contentId) { WebViewContentCache.load(context.cacheDir, contentId).orEmpty() }
            rememberWebViewState(
                data = content,
                baseUrl = WEB_VIEW_BASE_URL,
                mimeType = "text/html",
                settings = {
                    builtInZoomControls = true
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                },
            )
        }

    var showDropdown by remember { mutableStateOf(false) }
    var showConsoleSheet by remember { mutableStateOf(false) }

    // U7a-6：WebView 内可后退时先退网页，登记到 PageBackInterceptor（不再页面级 BackHandler）。
    // 登记时带上所在页：只拦本页的返回，压在下面的页里还开着的浮层不会吞掉栈顶页的返回
    val webBackTokenRoute = LocalPageRoute.current
    val webBackToken = remember { Any() }
    DisposableEffect(state.canGoBack) {
        if (state.canGoBack) {
            PageBackInterceptor.push(webBackToken, webBackTokenRoute) {
                state.goBack()
                true
            }
        } else {
            PageBackInterceptor.pop(webBackToken)
        }
        onDispose { PageBackInterceptor.pop(webBackToken) }
    }

    MochiPageScaffold(
        // 原生 WebView 保留独立视口，不录进 Compose 的模糊图层。
        scrollUnderTopBar = false,
        // 正文里有固定的搜索栏 / 工具条 / 全屏视图，骨架级的交界渐隐会糊到它们
        edgeFade = false,
        topBar = {
            MochiTitleBar(
                title = state.pageTitle?.takeIf { it.isNotEmpty() } ?: state.currentUrl ?: "",
                navigationIcon = { BackButton() },
                backgroundProgress = LocalMochiScrollEdgeProgress.current,
                backdrop = LocalKkBarBackdrop.current,
                actions = {
                    MochiBarGroup(navId = "actions") {
                        MochiBarGroupItem(
                            onClick = { state.reload() },
                            navId = "refresh",
                            contentKey = "refresh",
                        ) {
                            Icon(refresh, contentDescription = stringResource(R.string.webview_refresh))
                        }

                        MochiBarGroupItem(
                            onClick = { state.goForward() },
                            enabled = state.canGoForward,
                            navId = "forward",
                            contentKey = "arrow-forward",
                        ) {
                            Icon(arrowForward, contentDescription = stringResource(R.string.webview_forward))
                        }

                        val urlHandler = LocalUriHandler.current
                        MochiBarGroupDropdownItem(
                            expanded = showDropdown,
                            onExpandedChange = { showDropdown = it },
                            items =
                                kotlinx.collections.immutable.persistentListOf(
                                    MochiItem(
                                        label = stringResource(R.string.webview_open_in_browser),
                                        icon = { color -> Icon(public, contentDescription = null, tint = color) },
                                    ),
                                    MochiItem(
                                        label = stringResource(R.string.webview_console_logs),
                                        icon = { color -> Icon(bugReport, contentDescription = null, tint = color) },
                                    ),
                                ),
                            onItemClick = { index ->
                                showDropdown = false
                                when (index) {
                                    0 -> state.currentUrl?.let { url -> if (url.isNotBlank()) urlHandler.openUri(url) }
                                    1 -> showConsoleSheet = true
                                }
                            },
                            navId = "more",
                            contentKey = "ellipsis-vertical",
                            icon = { Icon(moreVert, contentDescription = stringResource(R.string.webview_more_options)) },
                        )
                    }
                },
            )
        },
    ) {
        WebView(state = state, modifier = Modifier.fillMaxSize().padding(it))
    }

    PrimaryBottomSheet(
        visible = showConsoleSheet,
        title = stringResource(R.string.webview_console_logs),
        imageVector = bugReport,
        onDismiss = { showConsoleSheet = false },
        scrollable = false,
    ) { _ ->
        SelectionContainer {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                if (state.consoleMessages.isEmpty()) {
                    item { MochiListSection { MochiListRow(title = stringResource(R.string.webview_no_console_messages)) } }
                } else {
                    mochiListSection("console-messages") {
                        rows(state.consoleMessages.size) { index ->
                            val message = state.consoleMessages[index]
                            Column(Modifier.padding(MochiListDefaults.RowPadding)) {
                                Text(
                                    text = "${message.messageLevel().name}: ${message.message()}",
                                    style = MochiTheme.textStyles.body,
                                    fontFamily = JetbrainsMono,
                                    color =
                                        when (message.messageLevel().name) {
                                            "ERROR" -> MochiTheme.colorScheme.error
                                            "WARNING" -> MochiTheme.colorScheme.secondary
                                            else -> MochiTheme.colorScheme.onSurface
                                        },
                                )
                                Text(
                                    text = stringResource(R.string.webview_console_source, message.sourceId(), message.lineNumber()),
                                    style = MochiTheme.textStyles.footnote,
                                    color = MochiTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
