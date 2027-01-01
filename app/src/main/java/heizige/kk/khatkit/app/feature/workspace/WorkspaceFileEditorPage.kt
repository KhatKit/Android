package heizige.kk.khatkit.app.feature.workspace

import ui.feice.mochi.basic.MochiBarButton

import androidx.compose.ui.platform.LocalResources
import heizige.kk.khatkit.app.R
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import heizige.kk.khatkit.uikit.mochi.Md3TextFieldWithState
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.webview.WebView
import heizige.kk.khatkit.app.core.ui.components.webview.rememberWebViewState
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.core.ui.theme.JetbrainsMono
import heizige.kk.khatkit.workspace.WorkspaceStorageArea
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import androidx.compose.ui.unit.Dp
import ui.feice.mochi.theme.MochiTheme

/**
 * 工作区文本文件编辑/预览页.
 *
 * FILES 区文件可编辑并保存; LINUX (rootfs) 区文件仅只读预览 (readOnly), 避免误改系统文件.
 */
@Composable
fun WorkspaceFileEditorPage(
    id: String,
    area: WorkspaceStorageArea,
    path: String,
) {
    val repository = rememberAppEntryPoint().workspaceRepository()
    val context = LocalContext.current
    val resources = LocalResources.current

    val scope = rememberCoroutineScope()
    val editable = area == WorkspaceStorageArea.FILES
    val fileName = path.substringAfterLast('/').ifBlank { path }
    val extension = fileName.substringAfterLast('.', "").lowercase()
    val supportsPreview = extension in setOf("html", "htm", "svg")
    var showPreview by rememberSaveable(id, area, path) { mutableStateOf(supportsPreview) }

    // 不能用 rememberTextFieldState: 它会把全文存进 saved state Bundle, 大文件切后台时触发 TransactionTooLargeException (#1953).
    // 内容本就由下方 LaunchedEffect 从磁盘加载, 无需 saveable.
    val textState = remember(id, area, path) { TextFieldState() }
    var loading by remember(id, area, path) { mutableStateOf(true) }
    var loadError by remember(id, area, path) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(id, area, path) {
        loading = true
        loadError = null
        runCatching {
            repository.readTextForPreview(id, area, path)
        }.onSuccess { content ->
            textState.setTextAndPlaceCursorAtEnd(content)
            loading = false
        }.onFailure {
            loadError = it.message ?: resources.getString(R.string.workspace_read_file_failed)
            loading = false
        }
    }

    MochiSettingsPageScaffold(
        contentMaxWidth = Dp.Infinity,
        scrollUnderTopBar = false,
        // 正文里有固定的搜索栏 / 工具条 / 全屏视图，骨架级的交界渐隐会糊到它们
        edgeFade = false,
        title = fileName,
        actions = {
            if (supportsPreview && !loading && loadError == null) {
                MochiBarButton(
                    text = stringResource(if (showPreview) R.string.workspace_source else R.string.workspace_preview),
                    navId = "workspace.preview",
                    onClick = { showPreview = !showPreview },
                )
            }
            if (editable && !loading && loadError == null) {
                MochiBarButton(
                    text = stringResource(R.string.common_save),
                    navId = "save",
                    enabled = !saving,
                    onClick = {
                        if (saving) return@MochiBarButton
                        saving = true
                        scope.launch {
                            runCatching {
                                repository.writeText(
                                    id = id,
                                    path = path,
                                    text = textState.text.toString(),
                                    overwrite = true,
                                )
                            }.onSuccess {
                                Toast.show(resources.getString(R.string.workspace_saved), isError = false)
                            }.onFailure {
                                Toast.show(it.message ?: resources.getString(R.string.workspace_save_failed), isError = true)
                            }
                            saving = false
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        when {
            loading -> KkLoadingSkeleton(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(innerPadding)
                    .padding(16.dp),
                rows = 6,
                avatar = false,
            )

            loadError != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
            ) {
                Text(
                    text = loadError ?: "",
                    color = MaterialTheme.colorScheme.error,
                )
            }

            showPreview -> WorkspaceWebPreview(
                content = textState.text.toString(),
                isSvg = extension == "svg",
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            )

            else -> Md3TextFieldWithState(
                state = textState,
                // 输入框在框内自己滚，滚动会经过嵌套滚动：顶栏交界的渐隐加在输入框上
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
                readOnly = !editable,
                lineLimits = TextFieldLineLimits.MultiLine(),
                textStyle = LocalTextStyle.current.copy(
                    fontFamily = JetbrainsMono,
                    fontSize = MochiTheme.textStyles.footnote.fontSize,
                    lineHeight = MochiTheme.textStyles.footnote.lineHeight,
                ),
                shape = MochiTheme.shapes.large,
            )
        }
    }
}

@Composable
private fun WorkspaceWebPreview(
    content: String,
    isSvg: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = rememberWebViewState(
        data = content,
        baseUrl = "https://workspace-preview.invalid/",
        mimeType = if (isSvg) "image/svg+xml" else "text/html",
        settings = {
            allowFileAccess = false
            allowContentAccess = false
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
        },
    )
    WebView(
        state = state,
        modifier = modifier,
    )
}
