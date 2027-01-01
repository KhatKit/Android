package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.app.core.ui.components.ui.settingAnchor
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import heizige.kk.khatkit.uikit.mochi.KkSkeleton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.network.toProxyOrNull
import heizige.kk.khatkit.app.core.ui.components.ui.CardGroup
import heizige.kk.khatkit.app.core.ui.components.ui.SwitchSetting
import heizige.kk.khatkit.app.core.ui.components.ui.settingItem
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import heizige.kk.khatkit.common.http.okhttp.Request
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import java.io.IOException
import java.util.concurrent.TimeUnit
import heizige.kk.khatkit.app.core.ui.icons.utility.visibility
import heizige.kk.khatkit.app.core.ui.icons.utility.visibilityOff
import ui.feice.mochi.theme.MochiTheme

private const val PROXY_TEST_URL = "https://www.google.com/generate_204"

@Composable
fun SettingPreferencesNetworkPage(vm: SettingViewModel = hiltViewModel()) {

    val httpClient = rememberAppEntryPoint().okHttpClient()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var userAgent by remember(settings.networkSetting.userAgent) {
        mutableStateOf(settings.networkSetting.userAgent)
    }
    var proxyUrl by remember(settings.networkSetting.proxyUrl) {
        mutableStateOf(settings.networkSetting.proxyUrl)
    }
    var proxyUsername by remember(settings.networkSetting.proxyUsername) {
        mutableStateOf(settings.networkSetting.proxyUsername)
    }
    var proxyPassword by remember(settings.networkSetting.proxyPassword) {
        mutableStateOf(settings.networkSetting.proxyPassword)
    }
    var proxyUrlDraft by remember { mutableStateOf("") }
    var proxyUsernameDraft by remember { mutableStateOf("") }
    var proxyPasswordDraft by remember { mutableStateOf("") }
    var proxyPasswordVisible by remember { mutableStateOf(false) }
    var proxyDialogVisible by remember { mutableStateOf(false) }
    val defaultUserAgent = "KhatKit-Android/${BuildConfig.VERSION_NAME}"
    val proxyUrlInvalid = proxyUrlDraft.isNotBlank() && proxyUrlDraft.toProxyOrNull() == null
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    var proxyTesting by remember { mutableStateOf(false) }
    var proxyTestResult by remember(proxyUrl, proxyUsername, proxyPassword) { mutableStateOf<String?>(null) }
    var proxyTestFailed by remember(proxyUrl, proxyUsername, proxyPassword) { mutableStateOf(false) }

    fun updateUserAgent(value: String) {
        userAgent = value
        vm.updateSettings(
            settings.copy(
                networkSetting = settings.networkSetting.copy(userAgent = value),
            )
        )
    }

    fun saveProxy() {
        vm.updateSettings(
            settings.copy(
                networkSetting = settings.networkSetting.copy(
                    proxyUrl = proxyUrlDraft,
                    proxyUsername = proxyUsernameDraft,
                    proxyPassword = proxyPasswordDraft,
                ),
            )
        )
    }

    fun resetProxy() {
        proxyUrlDraft = ""
        proxyUsernameDraft = ""
        proxyPasswordDraft = ""
    }

    fun testProxy() {
        val proxy = proxyUrl.toProxyOrNull() ?: return
        if (proxyTesting) return
        proxyTesting = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val testClient = httpClient.newBuilder()
                        .proxy(proxy)
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(10, TimeUnit.SECONDS)
                        .callTimeout(15, TimeUnit.SECONDS)
                        .build()
                    testClient.newCall(
                        Request.Builder()
                            .url(PROXY_TEST_URL)
                            .head()
                            .build()
                    ).execute().use { response ->
                        if (response.code != 204) {
                            throw IOException(resources.getString(R.string.setting_proxy_http_error, response.code, response.message))
                        }
                    }
                }
            }
            result.onSuccess {
                proxyTestResult = resources.getString(R.string.backup_page_connection_success)
                proxyTestFailed = false
                Toast.show(
                    proxyTestResult.orEmpty(),
                    isError = false,
                )
            }.onFailure { error ->
                proxyTestResult = resources.getString(
                    R.string.backup_page_connection_failed,
                    error.message.orEmpty(),
                )
                proxyTestFailed = true
                Toast.show(
                    proxyTestResult.orEmpty(),
                    isError = true,
                )
            }
            proxyTesting = false
        }
    }

    if (proxyDialogVisible) {
        AppDialog(
            onDismissRequest = { proxyDialogVisible = false },
            modifier = Modifier.imePadding(),
            title = {
                Text(stringResource(R.string.setting_page_preferences_network_proxy))
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Md3OutlinedTextFieldWithSlots(
                        value = proxyUrlDraft,
                        onValueChange = { proxyUrlDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(stringResource(R.string.setting_page_preferences_network_proxy))
                        },
                        placeholder = { Text(stringResource(R.string.setting_proxy_example)) },
                        supportingText = {
                            Text(
                                stringResource(
                                    if (proxyUrlInvalid) {
                                        R.string.setting_page_preferences_network_proxy_invalid
                                    } else {
                                        R.string.setting_page_preferences_network_proxy_desc
                                    }
                                )
                            )
                        },
                        isError = proxyUrlInvalid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true,
                        shape = MochiTheme.shapes.large
                    )
                    Md3OutlinedTextFieldWithSlots(
                        value = proxyUsernameDraft,
                        onValueChange = { proxyUsernameDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.backup_page_username)) },
                        singleLine = true,
                        shape = MochiTheme.shapes.large
                    )
                    Md3OutlinedTextFieldWithSlots(
                        value = proxyPasswordDraft,
                        onValueChange = { proxyPasswordDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.backup_page_password)) },
                        visualTransformation = if (proxyPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            MochiIconButton(
                                onClick = { proxyPasswordVisible = !proxyPasswordVisible },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    imageVector = if (proxyPasswordVisible) {
                                        visibilityOff
                                    } else {
                                        visibility
                                    },
                                    contentDescription = null,
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        shape = MochiTheme.shapes.large
                    )
                    MochiTextButton(
                        onClick = ::resetProxy,
                        modifier = Modifier.align(Alignment.End),
                        enabled = proxyUrlDraft.isNotEmpty() ||
                            proxyUsernameDraft.isNotEmpty() ||
                            proxyPasswordDraft.isNotEmpty(),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.setting_model_page_reset_to_default))
                    }
                }
            },
            confirmButton = {
                MochiTextButton(
                    onClick = {
                        saveProxy()
                        proxyDialogVisible = false
                    },
                    enabled = !proxyUrlInvalid,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.common_confirm))
                }
            },
        )
    }

    val barListState = rememberLazyListState()
    MochiSettingsPageScaffold(
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(barListState),
        title = stringResource(R.string.setting_page_preferences_network),
    ) { contentPadding ->
        ScrollToSettingGroup(barListState, 1, R.string.setting_page_preferences_network_auto_retry)
        LazyColumn(
            state = barListState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = contentPadding + PaddingValues(
                start = 8.dp,
                top = PageMetrics.TopContentPadding,
                end = 8.dp,
                bottom = 8.dp + PageMetrics.BottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item(key = "mochiBrowser") { MochiBrowserSettings(settings, vm::updateSettings) }
            item {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    settingItem(
                        SwitchSetting(
                            R.string.setting_page_preferences_network_auto_retry,
                            R.string.setting_page_preferences_network_auto_retry_desc,
                            checked = settings.networkSetting.enableAutoRetry,
                            onCheckedChange = { enabled ->
                                vm.updateSettings(
                                    settings.copy(
                                        networkSetting = settings.networkSetting.copy(
                                            enableAutoRetry = enabled,
                                        ),
                                    )
                                )
                            },
                        ),
                        anchor = settingAnchor(R.string.setting_page_preferences_network_auto_retry),
                    )
                }
            }
            item {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = {
                        Text(stringResource(R.string.setting_page_preferences_network_user_agent))
                    },
                ) {
                    item(
                        headlineContent = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Md3OutlinedTextFieldWithSlots(
                                    value = userAgent,
                                    onValueChange = ::updateUserAgent,
                                    modifier = Modifier.fillMaxWidth(),
                                    label = {
                                        Text(stringResource(R.string.setting_page_preferences_network_user_agent))
                                    },
                                    placeholder = { Text(defaultUserAgent) },
                                    supportingText = {
                                        Text(
                                            stringResource(
                                                R.string.setting_page_preferences_network_user_agent_desc,
                                                defaultUserAgent,
                                            )
                                        )
                                    },
                                    singleLine = true,
                                    shape = MochiTheme.shapes.large
                                )
                                MochiTextButton(
                                    onClick = { updateUserAgent("") },
                                    enabled = userAgent.isNotEmpty(),
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(R.string.setting_model_page_reset_to_default))
                                }
                            }
                        },
                    )
                }
            }
            item {
                CardGroup(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = {
                        Text(stringResource(R.string.setting_page_preferences_network_proxy))
                    },
                ) {
                    item(
                        onClick = {
                            proxyUrlDraft = proxyUrl
                            proxyUsernameDraft = proxyUsername
                            proxyPasswordDraft = proxyPassword
                            proxyPasswordVisible = false
                            proxyDialogVisible = true
                        },
                        headlineContent = {
                            Text(stringResource(R.string.setting_page_config))
                        },
                        supportingContent = {
                            Text(
                                if (proxyUrl.isBlank()) {
                                    stringResource(
                                        R.string.setting_page_preferences_network_proxy_desc
                                    )
                                } else {
                                    proxyUrl
                                }
                            )
                        },
                        // 点了是弹出代理配置对话框，不是进二级页，所以行尾不放 ›
                    )
                    item(
                        headlineContent = {
                            Text(stringResource(R.string.setting_provider_page_test_connection))
                        },
                        supportingContent = if (proxyTesting || proxyTestResult != null) {
                            {
                                KkSkeleton(loading = proxyTesting && proxyTestResult == null) {
                                    Text(
                                        text = proxyTestResult ?: stringResource(R.string.setting_provider_page_test_connection),
                                        color = if (proxyTestFailed) {
                                            MochiTheme.colorScheme.error
                                        } else {
                                            MochiTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        } else null,
                        trailingContent = {
                            MochiTextButton(
                                onClick = ::testProxy,
                                enabled = proxyUrl.toProxyOrNull() != null && !proxyTesting,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                if (proxyTesting) {
                                    KkActivityIndicator(size = 18.dp)
                                } else {
                                    Text(stringResource(R.string.setting_provider_page_test))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
