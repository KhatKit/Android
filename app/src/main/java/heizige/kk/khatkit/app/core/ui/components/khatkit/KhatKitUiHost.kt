package heizige.kk.khatkit.app.core.ui.components.khatkit

import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.KkSurface
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.ui.SheetAction
import heizige.kk.khatkit.ui.UiRequest
import heizige.kk.khatkit.ui.UiSheetOptions
import heizige.kk.khatkit.uikit.KhatKitForm
import heizige.kk.khatkit.uikit.NodeTreePage
import heizige.kk.khatkit.ui.UiNode
import androidx.compose.runtime.key
import heizige.kk.khatkit.app.core.ui.components.ui.SkeletonAsyncImage
import heizige.kk.khatkit.uikit.KhatKitPage
import heizige.kk.khatkit.uikit.KhatKitPageAction
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import heizige.kk.khatkit.app.core.ui.icons.utility.checkCircle
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.utility.deleteForever
import heizige.kk.khatkit.app.core.ui.icons.files.description
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.app.core.ui.icons.navigation.refresh
import heizige.kk.khatkit.app.core.ui.icons.files.save
import heizige.kk.khatkit.app.core.ui.icons.settings.vpnKey
import heizige.kk.khatkit.app.core.ui.icons.utility.warning
import heizige.kk.khatkit.app.core.ui.components.webview.WebView
import heizige.kk.khatkit.app.core.ui.components.webview.applyScriptWebOptions
import heizige.kk.khatkit.app.core.ui.components.webview.rememberWebViewState
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.Screen
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole

/** 结果卡片在宽屏下的内容最大宽度。 */
private val SHOW_CONTENT_MAX_WIDTH = 840.dp

/** 卡片网页登录 WebView 的默认高度（桌面模式下页面整体缩放到屏幕宽度）。 */
private val WEB_PAGE_HEIGHT = 480.dp

/**
 * 卡片声明的 `icon` 名 → 应用图标。
 *
 * 命不中时返回 null：顶栏只放图标按钮，没有图标的动作退回内容区文字按钮，
 * 避免出现无图标的空按钮。
 */
@Composable
private fun sheetIcon(name: String): ImageVector? = when (name.trim().lowercase()) {
    "key", "key_round", "vpn_key", "login", "password" -> vpnKey
    "save", "save_cookie", "download" -> save
    "info", "info_status", "cookie_status" -> description
    "delete", "clear", "clear_cookie", "delete_forever" -> deleteForever
    "more", "more_vert", "overflow" -> moreVert
    "close", "cancel" -> close
    "refresh", "reload" -> refresh
    else -> null
}

@Composable
private fun SheetAction.toPageAction(): KhatKitPageAction? {
    val vector = sheetIcon(icon)
    if (vector == null || event.isBlank() || label.isBlank()) return null
    return KhatKitPageAction(event = event, label = label, imageVector = vector)
}

/**
 * 卡片 ui bridge 的宿主挂载点（设计文档 7.2）。
 *
 * 卡片执行时（可能在聊天流里），脚本线程阻塞等待；这里在 Compose 主线程
 * 渲染表单/确认/进度/结果卡片，交互后把值回传。渲染层在 :khatkit-ui。
 *
 * 页面外观全部来自 `UiSheetOptions`（`ui.form` / `ui.show` / `ui.screen` / `ui.sheet` 的 options）：
 * fullscreen / height / hide_topbar / hide_bottombar / dismissable / orientation。
 * orientation 生效期间把 Activity 方向锁到横屏或竖屏（`SCREEN_ORIENTATION_SENSOR_*`），
 * 页面关闭（或请求变化）后还原 UNSPECIFIED；`auto` 用 FULL_SENSOR 跟随传感器。
 */
@Composable
fun KhatKitUiHost() {
    val provider = rememberAppEntryPoint().khatKitToolProvider()
    // 宿主在场/离场：Compose 层不在场时（后台/无宿主）UiBridgeHost 不再挂满 300s，
    // 而是给 1.5s 挂载宽限后立即返回 nil，脚本按「用户没给值」继续跑。
    DisposableEffect(provider) {
        provider.onUiHostAttached()
        onDispose { provider.onUiHostDetached() }
    }
    val queued by provider.uiRequest.collectAsStateWithLifecycle()
    val pageCards by provider.pageCards.collectAsStateWithLifecycle()
    // 欢迎页小组件点开的卡片整页自己渲染它的节点树请求，这里不再弹层。
    val request = queued?.takeUnless { provider.isPageHosted(it, pageCards) }
    val progress by provider.uiProgress.collectAsStateWithLifecycle()

    // 弹层声明的方向（orientation / 旧 landscape）：关闭或请求变化后还原用户原本的设置。
    val orientation = when (val current = queued) {
        is UiRequest.Sheet -> current.options.effectiveOrientation
        is UiRequest.Form -> current.options.effectiveOrientation
        is UiRequest.Show -> current.options.effectiveOrientation
        is UiRequest.FormTree -> current.options.effectiveOrientation
        is UiRequest.Screen -> current.options.effectiveOrientation
        is UiRequest.ShowTree -> current.options.effectiveOrientation
        else -> null
    }
    val activity = LocalActivity.current
    DisposableEffect(orientation) {
        if (orientation != null) {
            activity?.requestedOrientation = when (orientation) {
                UiSheetOptions.ORIENTATION_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                UiSheetOptions.ORIENTATION_AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            onDispose {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        } else {
            onDispose { }
        }
    }

    val nav = LocalKkNavController.current
    LaunchedEffect(request, pageCards) {
        val current = request?.takeIf { it.pageHostable } ?: return@LaunchedEffect
        val name = provider.uiRequestPage(current)
        val route = Screen.CardInteraction(name)
        // Existing card pages own subsequent form/login/result requests too.
        if (name !in pageCards && nav?.current != route) nav?.navigate(route)
    }
    val confirmation = queued as? UiRequest.Confirm
    MochiDialog(
        visible = confirmation != null,
        onDismissRequest = { if (provider.uiRequest.value === confirmation) provider.answerConfirm(false) },
        title = confirmation?.title.orEmpty(),
        message = confirmation?.message,
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.khatkit_action_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(
                stringResource(if (confirmation?.danger == true) R.string.khatkit_confirm_danger else R.string.khatkit_confirm),
                role = if (confirmation?.danger == true) MochiDialogActionRole.Destructive else MochiDialogActionRole.Primary,
                onClick = { if (provider.uiRequest.value === confirmation) provider.answerConfirm(true) },
            ),
        ),
    )

        progress?.let { (ratio, label) ->
            Popup(alignment = Alignment.BottomCenter) {
                KkSurface(
                    modifier = Modifier
                        .systemBarsPadding()
                        .padding(bottom = 48.dp)
                        .widthIn(max = 320.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        KkProgressIndicator(
                            progress = ratio,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                        )
                    }
                }
            }
        }

        // 媒体 / 目录选择器：与表单弹层并列挂载，独立于 ui request 生命周期
        KhatKitPickerHost(provider)
}

/** Render all legacy and node-tree bridge requests in the enclosing Mochi route. */
@Composable
internal fun KhatKitRequestPage(request: UiRequest, provider: KhatKitToolProvider) {
    when (request) {
        is UiRequest.Sheet -> ActionPage(
            request.title, request.url, request.isWeb, request.options,
            request.topBarActions.mapNotNull { it.toPageAction() },
            request.overflowActions.mapNotNull { it.toPageAction() },
            request.contentActions,
            onAction = { event, values -> provider.selectSheetAction(event, values) },
            onDismiss = { provider.dismissUi() },
        )
        is UiRequest.Form -> key(request) {
            if (KhatKitSchemaFormSpec.isSchemaDriven(request.items)) {
                KhatKitSchemaForm(title = request.title, items = request.items,
                    onSubmit = { provider.submitForm(it) }, onCancel = { provider.dismissUi() },
                    options = request.options,
                    pickerHost = provider.formPickerHost)
            } else {
                KhatKitForm(title = request.title, items = request.items,
                    onSubmit = { provider.submitForm(it) }, onCancel = { provider.dismissUi() },
                    options = request.options,
                    pickerHost = provider.formPickerHost)
            }
        }
        is UiRequest.Show -> ShowCardPage(request.card, request.options) { provider.dismissUi() }
        is UiRequest.Screen, is UiRequest.FormTree, is UiRequest.ShowTree -> KhatKitTreeRequest(request, provider)
        is UiRequest.Confirm -> Unit
    }
}

/** 节点树请求（ui.form 树 / ui.screen / ui.show 树）；卡片整页也用它，在页内渲染。 */
@Composable
internal fun KhatKitTreeRequest(request: UiRequest, provider: KhatKitToolProvider) {
    when (request) {
        is UiRequest.FormTree -> key(request) {
            TreePage(request.title, request.root, request.options, provider, form = true)
        }
        // 不用 key(current)：换页/触底加载时保持同一份页面组合，
        // 滚动位置才有连续状态（滚动归零/守卫分别由 scrollKey/contentKey 控制）。
        is UiRequest.Screen -> {
            TreePage(request.title, request.root, request.options, provider, pages = request.pages)
        }
        is UiRequest.ShowTree -> key(request) {
            TreePage(request.title, request.root, request.options, provider, readOnly = true)
        }
        else -> Unit
    }
}

@Composable
internal fun TreePage(
    title: String,
    root: UiNode,
    options: UiSheetOptions,
    provider: KhatKitToolProvider,
    form: Boolean = false,
    readOnly: Boolean = false,
    pages: Map<String, heizige.kk.khatkit.ui.UiScreenPage> = emptyMap(),
) {
    NodeTreePage(
        title = title, root = root, options = options, form = form, readOnly = readOnly,
        pickerHost = provider.formPickerHost,
        pages = pages,
        onAction = { event, values ->
            if (form) provider.submitForm(values) else provider.submitScreen(event, values)
        },
        onDismiss = { provider.dismissUi() },
        markdown = { text, modifier -> Box(modifier) { MarkdownBlock(text) } },
        image = { src, description, modifier ->
            val model = when {
                src.startsWith("content://") -> android.net.Uri.parse(src)
                src.startsWith("https://") -> src
                else -> java.io.File(src)
            }
            SkeletonAsyncImage(model = model, contentDescription = description, modifier = modifier)
        },
    )
}

/**
 * 操作页面（`ui.sheet` 与卡片网页登录 `web.openLogin` 共用）。
 *
 * - [headerActions] / [overflowActions] 由脚本在 action 里用 `icon` + `placement` 声明，
 *   渲染成页面顶栏右侧的图标按钮与溢出菜单（网页登录的「登录并保存 Cookie」走这里）；
 * - [contentActions] 仍是内容区底部的文字按钮，保持历史行为；
 * - [options] 里的 `desktop` / `user_agent` 决定网页渲染方式（桌面模式），
 *   宿主不内置任何 UA；点击动作时把当前 WebView URL 一起回传，顶栏保存按钮据此
 *   按当前域名存 Cookie。
 */
@Composable
private fun ActionPage(
    title: String,
    url: String?,
    isWeb: Boolean,
    options: UiSheetOptions,
    headerActions: List<KhatKitPageAction>,
    overflowActions: List<KhatKitPageAction>,
    contentActions: List<SheetAction>,
    onAction: (String, Map<String, Any?>) -> Unit,
    onDismiss: () -> Unit,
) {
    // 顶栏图标按钮 / 溢出菜单 / 内容区按钮点击时都带上当前 WebView URL，
    // 网页登录据此按「当前域名」读取并保存 Cookie（登录后常已跳到别的域名）。
    val currentUrl = remember { mutableStateOf<String?>(null) }
    val fire: (KhatKitPageAction) -> Unit = { action ->
        onAction(action.event, currentUrl.value?.let { mapOf("currentUrl" to it) } ?: emptyMap())
    }

    KhatKitPage(
        title = title,
        imageVector = description,
        options = options,
        dismissText = stringResource(R.string.khatkit_close),
        headerActions = headerActions,
        overflowActions = overflowActions,
        overflowIcon = moreVert,
        onAction = fire,
        onDismiss = onDismiss,
    ) {
        val webState = if (!url.isNullOrBlank()) {
            rememberWebViewState(
                url = url,
                // 只对网页登录页面应用脚本声明的渲染开关，宿主不内置 UA
                settings = {
                    if (isWeb) applyScriptWebOptions(options.desktop, options.userAgent)
                },
            )
        } else {
            null
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            webState?.let { state ->
                val pageUrl = state.currentUrl
                // WebView 跳转后回传 URL 也要跟着变，所以每次重组都同步。
                SideEffect { currentUrl.value = pageUrl ?: url }
                WebView(
                    state = state,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WEB_PAGE_HEIGHT),
                )
            }
            contentActions.forEach { action ->
                if (action.event.isNotBlank() && action.label.isNotBlank()) {
                    MochiTextButton(
                        onClick = {
                            onAction(
                                action.event,
                                currentUrl.value?.let { mapOf("currentUrl" to it) } ?: emptyMap(),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(action.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmSheetContent(message: String, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (message.isNotBlank()) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            MochiTextButton(onClick = onCancel) {
                Text(stringResource(R.string.khatkit_action_cancel))
            }
        }
    }
}

@Composable
private fun ShowCardPage(
    card: Map<String, Any?>,
    options: UiSheetOptions,
    onDismiss: () -> Unit,
) {
    val title = card["title"]?.toString()?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.khatkit_show_result_title)
    val content = (card["markdown"] ?: card["text"] ?: card["content"])?.toString()

    KhatKitPage(
        title = title,
        imageVector = description,
        options = options,
        dismissText = stringResource(R.string.khatkit_close),
        onDismiss = onDismiss,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(modifier = Modifier.widthIn(max = SHOW_CONTENT_MAX_WIDTH)) {
                if (content != null) {
                    MarkdownBlock(content)
                } else {
                    Text(card.entries.joinToString("\n") { "${it.key}: ${it.value}" })
                }
            }
        }
    }
}
