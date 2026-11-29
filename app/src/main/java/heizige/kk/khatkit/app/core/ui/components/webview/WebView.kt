package heizige.kk.khatkit.app.core.ui.components.webview

import android.annotation.SuppressLint
import android.net.http.SslError
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicatorType
import android.graphics.Bitmap
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams
import android.webkit.ConsoleMessage
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import heizige.kk.khatkit.uikit.mochi.LocalMochiTitleScroll
import kotlin.math.abs

private const val TAG = "WebView"

private fun String?.isRemoteDocumentUrl(): Boolean =
    this?.startsWith("https://", ignoreCase = true) == true ||
        this?.startsWith("http://", ignoreCase = true) == true

/**
 * 按卡片脚本声明的开关设置网页渲染方式（`web.openLogin` 的 `options`）。
 *
 * 宿主**不内置任何浏览器 User-Agent**：`userAgent` 为空就保留 WebView 默认 UA，
 * 脚本要电脑版页面就自己传 `desktop = true` + 一个不含移动端标识的 `user_agent`。
 * 未声明任何开关时本函数是 no-op，其他 WebView 页面因此完全不受影响。
 */
@SuppressLint("SetJavaScriptEnabled")
fun WebSettings.applyScriptWebOptions(desktop: Boolean, userAgent: String?) {
    val ua = userAgent?.trim()?.ifBlank { null }
    if (!desktop && ua == null) return
    if (ua != null) userAgentString = ua
    if (!desktop) return
    // 桌面布局：宽视口 + overview（页面整体缩放到屏幕宽度）+ 缩放。
    useWideViewPort = true
    loadWithOverviewMode = true
    setSupportZoom(true)
    builtInZoomControls = true
    displayZoomControls = false
    javaScriptEnabled = true
    domStorageEnabled = true
}

internal class MyWebChromeClient(private val state: WebViewState) : WebChromeClient() {
    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        state.loadingProgress = newProgress / 100f
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        state.pageTitle = title
    }

    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
        state.pushConsoleMessage(consoleMessage)
        if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR || consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.WARNING) {
            Log.e(
                TAG,
                "onConsoleMessage:  ${consoleMessage.message()}  ${consoleMessage.lineNumber()}  ${consoleMessage.sourceId()}"
            )
        }
        return super.onConsoleMessage(consoleMessage);
    }
}

internal class MyWebViewClient(val state: WebViewState) : WebViewClient() {
    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        return WebViewLocalAssets.intercept(view.context.applicationContext, request.url)
            ?: super.shouldInterceptRequest(view, request)
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        state.isLoading = true
        state.loadingProgress = 0f
        state.currentUrl = url // Update current URL
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        super.onPageCommitVisible(view, url)
        if (url == state.currentUrl && (url != "about:blank" || state.content is WebContent.Data)) {
            state.hasVisibleDocument = true
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        if (url == state.currentUrl) {
            state.finishLoading(
                view,
                documentVisible = url != "about:blank" || state.content is WebContent.Data,
            )
        }
    }

    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
        super.onReceivedError(view, request, error)
        if (request?.isForMainFrame == true) {
            state.finishLoading(view, documentVisible = true)
        }
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?,
    ) {
        super.onReceivedHttpError(view, request, errorResponse)
        if (request?.isForMainFrame == true) {
            state.finishLoading(view, documentVisible = true)
        }
    }

    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
        // Preserve WebView's default cancellation; an invalid certificate is never accepted.
        super.onReceivedSslError(view, handler, error)
        if (error?.url == state.currentUrl) {
            state.finishLoading(view, documentVisible = true)
        }
    }
}

private fun WebView.resetState(
    interfaces: Map<String, Any>,
    clearClients: Boolean = false,
) {
    stopLoading()
    interfaces.forEach { (name, _) ->
        removeJavascriptInterface(name)
    }
    if (clearClients) {
        webChromeClient = null
        webViewClient = WebViewClient()
    }
}

private fun WebView.release(interfaces: Map<String, Any>) {
    resetState(interfaces, clearClients = true)
    loadUrl("about:blank")
    clearHistory()
    removeAllViews()
    destroy()
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun WebView(
    state: WebViewState,
    modifier: Modifier = Modifier,
    onCreated: (WebView) -> Unit = {},
    onUpdated: (WebView) -> Unit = {},
) {
    // Remember the clients based on the state
    val webChromeClient = remember(state) { MyWebChromeClient(state) }
    val webViewClient = remember(state) { MyWebViewClient(state) }
    val titleScroll by rememberUpdatedState(LocalMochiTitleScroll.current)

    Box(
        modifier = modifier
    ) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.MATCH_PARENT
                    )

                    // A new native view starts without a rendered document, even when state survives.
                    state.lastLoadedUrl = null
                    state.lastLoadedData = null
                    state.hasVisibleDocument = false
                    state.webView = this // Assign the WebView instance to the state

                    onCreated(this)

                    // WebView handles its own scrolling. Observe only single-finger vertical drags.
                    val slop = ViewConfiguration.get(context).scaledTouchSlop
                    var startX = 0f
                    var startY = 0f
                    var lastY = 0f
                    var trackDrag = false
                    var verticalDrag = false
                    setOnTouchListener { view, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                startX = event.rawX
                                startY = event.rawY
                                lastY = startY
                                trackDrag = true
                                verticalDrag = false
                            }
                            MotionEvent.ACTION_MOVE -> if (trackDrag) {
                                val y = event.rawY
                                if (!verticalDrag && abs(y - startY) > slop && abs(y - startY) > abs(event.rawX - startX)) {
                                    verticalDrag = true
                                    lastY = y
                                } else if (!verticalDrag && abs(event.rawX - startX) > slop) {
                                    trackDrag = false
                                }
                                if (verticalDrag) {
                                    titleScroll?.onNativeDrag(y - lastY, view.canScrollVertically(-1))
                                    lastY = y
                                }
                            }
                            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                if (verticalDrag) titleScroll?.settle()
                                trackDrag = false
                                verticalDrag = false
                            }
                        }
                        false
                    }

                    settings.javaScriptEnabled = true // Enable JavaScript
                    settings.domStorageEnabled = true
                    settings.allowContentAccess = true
                    settings.apply(state.settings)

                    // Use the created clients
                    this.webChromeClient = webChromeClient
                    this.webViewClient = webViewClient

                    state.interfaces.forEach { (name, obj) ->
                        addJavascriptInterface(obj, name)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(), // Make WebView fill the width
            onReset = {
                if (state.isLoading) {
                    state.lastLoadedUrl = null
                    state.lastLoadedData = null
                }
                it.resetState(state.interfaces)
                state.finishLoading(it)
                Log.d(TAG, "AndroidView: Resetting WebView")
            },
            onRelease = {
                if (state.webView === it) {
                    state.webView = null
                    state.finishLoading(it)
                }
                it.release(state.interfaces)
                Log.d(TAG, "AndroidView: Releasing WebView")
            },
            update = { webView ->
                val previousState = (webView.webViewClient as? MyWebViewClient)?.state
                if (previousState != null && previousState !== state) {
                    state.hasVisibleDocument = previousState.hasVisibleDocument
                    if (previousState.webView === webView) previousState.webView = null
                }
                state.webView = webView
                state.interfaces.forEach { (name, obj) ->
                    webView.addJavascriptInterface(obj, name)
                }
                Log.d(TAG, "AndroidView: Updating WebView")
                // A changed remembered state must receive this view's subsequent load callbacks.
                webView.webChromeClient = webChromeClient
                webView.webViewClient = webViewClient

                // Update settings that might change
                webView.settings.javaScriptEnabled = state.javaScriptEnabled

                when (val content = state.content) {
                    is WebContent.Url -> {
                        val url = content.url
                        // Progress and in-page navigation must not resubmit the original URL.
                        if (url.isNotEmpty() && (content != state.lastLoadedUrl || state.forceReload)) {
                            state.lastLoadedUrl = content
                            state.lastLoadedData = null
                            state.isLoading = true
                            state.currentUrl = url
                            state.loadingProgress = 0f
                            webView.loadUrl(content.url, content.additionalHttpHeaders)
                            state.forceReload = false // Reset force reload flag
                        }
                    }

                    is WebContent.Data -> {
                        if (content != state.lastLoadedData || state.forceReload) {
                            state.lastLoadedUrl = null
                            webView.loadDataWithBaseURL(
                                content.baseUrl,
                                content.data,
                                content.mimeType,
                                content.encoding,
                                content.historyUrl
                            )
                            state.lastLoadedData = content
                            state.forceReload = false
                        }
                    }

                    WebContent.NavigatorOnly -> {
                        // NO-OP: State changes related to navigation are handled by the methods in WebViewState
                    }
                }
                onUpdated(webView)
            }
        )

        if (
            state.isLoading && !state.hasVisibleDocument &&
            state.content !is WebContent.Data && state.currentUrl.isRemoteDocumentUrl()
        ) {
            // This sibling has no input/focus handlers and only clears its own placeholder semantics.
            // The native page and the surrounding browser controls remain interactive.
            KkLoadingSkeleton(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                rows = 5,
                avatar = false,
                card = false,
            )
        }

        // Loading Progress Indicator
        if (state.isLoading) {
            KkProgressIndicator(type = KkProgressIndicatorType.Linear,
                progress = { state.loadingProgress },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// --- State and Content Definition ---
sealed class WebContent {
    data class Url(
        val url: String,
        val additionalHttpHeaders: Map<String, String> = emptyMap(),
        val clearHistory: Boolean = false
    ) : WebContent()

    data class Data(
        val data: String,
        val baseUrl: String? = null,
        val encoding: String = "utf-8",
        val mimeType: String? = null,
        val historyUrl: String? = null
    ) : WebContent()

    data object NavigatorOnly : WebContent()
}

@Stable // Mark as Stable for better Compose performance
class WebViewState(
    initialContent: WebContent = WebContent.NavigatorOnly,
    val interfaces: Map<String, Any> = emptyMap(),
    val settings: WebSettings.() -> Unit = {}
) {
    // --- Content State ---
    var content: WebContent by mutableStateOf(initialContent)
    internal var forceReload: Boolean by mutableStateOf(false) // Internal state to force URL reload if needed
    internal var lastLoadedUrl: WebContent.Url? = null
    internal var lastLoadedData: WebContent.Data? = null

    // --- Loading State ---
    var isLoading: Boolean by mutableStateOf(
        (initialContent as? WebContent.Url)?.url.isRemoteDocumentUrl(),
    )
        internal set // Only WebViewClients should modify this
    var loadingProgress: Float by mutableFloatStateOf(0f)
        internal set
    internal var hasVisibleDocument: Boolean by mutableStateOf(false)

    // --- Page Information ---
    var pageTitle: String? by mutableStateOf(null)
        internal set
    var currentUrl: String? by mutableStateOf((initialContent as? WebContent.Url)?.url)
        internal set

    // --- Navigation State ---
    var canGoBack: Boolean by mutableStateOf(false)
        internal set
    var canGoForward: Boolean by mutableStateOf(false)
        internal set

    // --- Console Message ---
    var consoleMessages: List<ConsoleMessage> by mutableStateOf(emptyList())
        internal set

    // --- Settings ---
    var javaScriptEnabled: Boolean by mutableStateOf(true) // Example setting

    // --- WebView Instance ---
    // Hold the WebView instance internally to perform actions.
    // Be cautious with this reference, ensure it doesn't leak context.
    internal var webView: WebView? by mutableStateOf(null)

    // --- Public Actions ---

    fun loadUrl(
        url: String,
        additionalHttpHeaders: Map<String, String> = emptyMap()
    ) {
        // Determine if reload is needed: same URL or explicit force flag set elsewhere
        forceReload =
            (content is WebContent.Url && (content as WebContent.Url).url == url) || forceReload
        content = WebContent.Url(url, additionalHttpHeaders)
    }

    fun loadData(
        data: String,
        baseUrl: String? = null,
        encoding: String = "utf-8",
        mimeType: String? = null,
        historyUrl: String? = null
    ) {
        content = WebContent.Data(data, baseUrl, encoding, mimeType, historyUrl)
    }

    // --- Navigation Methods ---
    fun goBack() {
        webView?.goBack()
    }

    fun goForward() {
        webView?.goForward()
    }

    fun reload() {
        // Refresh the current browser location after link/back navigation.
        // Data documents must instead resubmit their original HTML.
        val currentView = webView
        if (content is WebContent.Data || currentView == null) forceReload = true
        else currentView.reload()
    }

    fun stopLoading() {
        webView?.stopLoading()
        finishLoading(webView)
    }

    internal fun finishLoading(view: WebView?, documentVisible: Boolean = false) {
        isLoading = false
        loadingProgress = 0f
        if (documentVisible) hasVisibleDocument = true
        pageTitle = view?.title
        canGoBack = view?.canGoBack() == true
        canGoForward = view?.canGoForward() == true
    }

    fun clearHistory() {
        webView?.clearHistory()
    }

    fun pushConsoleMessage(message: ConsoleMessage) {
        consoleMessages = consoleMessages + message
        if (consoleMessages.size > 64) { // Limit to 64 messages
            consoleMessages = consoleMessages.takeLast(64)
        }
    }
}

@Composable
fun rememberWebViewState(
    url: String = "about:blank",
    additionalHttpHeaders: Map<String, String> = emptyMap(),
    interfaces: Map<String, Any> = emptyMap(),
    settings: WebSettings.() -> Unit = {},
) = remember(url, additionalHttpHeaders) { // Use keys for better recomposition control
    WebViewState(
        initialContent = WebContent.Url(url, additionalHttpHeaders),
        interfaces = interfaces,
        settings = settings
    )
}

@Composable
fun rememberWebViewState(
    data: String,
    baseUrl: String? = null,
    encoding: String = "utf-8",
    mimeType: String? = null,
    historyUrl: String? = null,
    interfaces: Map<String, Any> = emptyMap(),
    settings: WebSettings.() -> Unit = {},
) = remember(data, baseUrl, encoding, mimeType, historyUrl) { // Use keys
    WebViewState(
        initialContent = WebContent.Data(data, baseUrl, encoding, mimeType, historyUrl),
        interfaces = interfaces,
        settings = settings
    )
}
