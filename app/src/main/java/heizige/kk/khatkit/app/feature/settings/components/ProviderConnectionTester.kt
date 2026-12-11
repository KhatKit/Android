package heizige.kk.khatkit.app.feature.settings.components

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.feature.settings.helper.ProviderConnectionTestHelper
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ai.ModelSelector
import heizige.kk.khatkit.app.core.ui.theme.extendColors
import heizige.kk.khatkit.app.core.util.UiState
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.icons.utility.error
import heizige.kk.khatkit.app.core.ui.icons.utility.link
import heizige.kk.khatkit.uikit.mochi.KkSkeletonBlock
import heizige.kk.khatkit.uikit.mochi.kkAnimateContentSize
import ui.feice.mochi.icons.MochiIonicon



@Composable
fun ProviderConnectionTester(
    internalProvider: ProviderSetting,
    /** 打开测试弹窗的入口；默认是一个链接图标按钮，设置页里可以换成一整行。 */
    trigger: @Composable (open: () -> Unit) -> Unit = { open ->
        MochiIconButton(onClick = open, shapes = IconButtonDefaults.shapes()) {
            Icon(link, null)
        }
    },
) {
    var showTestDialog by remember { mutableStateOf(false) }
    val providerManager = rememberAppEntryPoint().providerManager()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val settingProviderPageTestToolCalled = stringResource(R.string.setting_provider_page_test_tool_called)
    val settingProviderPageTestToolNotCalled = stringResource(R.string.setting_provider_page_test_tool_not_called)

    trigger { showTestDialog = true }

    if (showTestDialog) {
        var model by remember(internalProvider) {
            mutableStateOf(internalProvider.models.firstOrNull { it.type == ModelType.CHAT })
        }
        var nonStreamingState: UiState<String> by remember { mutableStateOf(UiState.Idle) }
        var streamingState: UiState<String> by remember { mutableStateOf(UiState.Idle) }
        var toolsState: UiState<String> by remember { mutableStateOf(UiState.Idle) }
        var streamingText by remember { mutableStateOf("") }
        var testJob by remember { mutableStateOf<Job?>(null) }
        DisposableEffect(Unit) {
            onDispose { testJob?.cancel() }
        }
        val testing = nonStreamingState is UiState.Loading ||
            streamingState is UiState.Loading || toolsState is UiState.Loading

        fun resetStates() {
            nonStreamingState = UiState.Idle
            streamingState = UiState.Idle
            toolsState = UiState.Idle
            streamingText = ""
        }

        AppDialog(
            onDismissRequest = { showTestDialog = false },
            title = {
                Text(stringResource(R.string.setting_provider_page_test_connection))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ModelSelector(
                        modelId = model?.id,
                        providers = listOf(internalProvider),
                        type = ModelType.CHAT,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        model = it
                    }

                    TestResultItem(
                        label = stringResource(R.string.setting_provider_page_test_non_streaming),
                        state = nonStreamingState,
                        resultText = (nonStreamingState as? UiState.Success)?.data ?: ""
                    )

                    TestResultItem(
                        label = stringResource(R.string.setting_provider_page_test_streaming),
                        state = streamingState,
                        resultText = streamingText
                    )

                    TestResultItem(
                        label = stringResource(R.string.setting_provider_page_test_tool_call),
                        state = toolsState,
                        resultText = (toolsState as? UiState.Success)?.data ?: ""
                    )
                }
            },
            dismissButton = {
                MochiTextButton(onClick = { showTestDialog = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                MochiTextButton(
                    onClick = {
                        val selectedModel = model ?: return@MochiTextButton
                        val provider = providerManager.getProviderByType(internalProvider)
                        val tester = ProviderConnectionTestHelper(provider)
                        resetStates()
                        testJob = scope.launch {
                            launch {
                                runCatching {
                                    nonStreamingState = UiState.Loading
                                    val text = tester.nonStreaming(internalProvider, selectedModel)
                                    nonStreamingState = UiState.Success(text)
                                }.onFailure {
                                    if (it is CancellationException) throw it
                                    nonStreamingState = UiState.Error(it)
                                }
                            }
                            launch {
                                runCatching {
                                    streamingState = UiState.Loading
                                    tester.streaming(internalProvider, selectedModel) { text ->
                                        streamingText += text
                                    }
                                    streamingState = UiState.Success("")
                                }.onFailure {
                                    if (it is CancellationException) throw it
                                    streamingState = UiState.Error(it)
                                }
                            }
                            launch {
                                runCatching {
                                    toolsState = UiState.Loading
                                    val message = tester.tools(internalProvider, selectedModel)
                                    val toolCall = message.parts
                                        .filterIsInstance<UIMessagePart.Tool>()
                                        .firstOrNull()
                                    val resultText = if (toolCall != null) {
                                        String.format(settingProviderPageTestToolCalled, toolCall.toolName, toolCall.input)
                                    } else {
                                        val text = message.parts
                                            .filterIsInstance<UIMessagePart.Text>()
                                            .joinToString("") { it.text }
                                        String.format(settingProviderPageTestToolNotCalled, text)
                                    }
                                    toolsState = UiState.Success(resultText)
                                }.onFailure {
                                    if (it is CancellationException) throw it
                                    toolsState = UiState.Error(it)
                                }
                            }
                        }
                    },
                    enabled = model != null && !testing,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.setting_provider_page_test))
                }
            }
        )
    }
}

@Composable
private fun TestResultItem(
    label: String,
    state: UiState<String>,
    resultText: String
) {
    var showErrorSheet by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().kkAnimateContentSize(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(120.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        when (state) {
            is UiState.Idle -> Text(
                text = "—",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            is UiState.Loading -> {
                if (resultText.isNotBlank()) {
                    Text(
                        text = resultText,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KkSkeletonBlock(Modifier.fillMaxWidth().height(16.dp))
                        KkSkeletonBlock(Modifier.fillMaxWidth(0.7f).height(16.dp))
                    }
                }
            }
            is UiState.Success -> Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MochiIonicon(
                    "checkmark-circle",
                    tint = MaterialTheme.extendColors.green6,
                )
                if (resultText.isNotBlank()) {
                    Text(
                        text = resultText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            is UiState.Error -> Text(
                text = state.error.message ?: stringResource(R.string.error_title_operation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extendColors.red6,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable { showErrorSheet = true }
            )
        }
    }

    if (showErrorSheet && state is UiState.Error) {
        val stackTrace = remember(state.error) {
            state.error.stackTraceToString()
        }
        PrimaryBottomSheet(
            visible = true,
            title = label,
            imageVector = error,
            onDismiss = { showErrorSheet = false },
            scrollable = false,
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = state.error.message ?: "Error",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extendColors.red6
                )
                Text(
                    text = stackTrace,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
