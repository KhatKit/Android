package heizige.kk.khatkit.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.onboarding.GreetingViewModel.Status
import heizige.kk.khatkit.app.feature.settings.components.ProviderConfigure
import heizige.kk.khatkit.app.feature.settings.helper.isValidBaseUrl
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiLazySheetScaffold
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiDefaults

private fun ProviderSetting.ApiKey.hasConnection(): Boolean {
    if (this is ProviderSetting.Google && vertexAI) {
        return if (useServiceAccount) {
            serviceAccountEmail.isNotBlank() && privateKey.isNotBlank() &&
                projectId.isNotBlank() && location.isNotBlank()
        } else apiKey.isNotBlank()
    }
    return apiKey.isNotBlank() && baseUrl.isValidBaseUrl()
}

@Composable
internal fun GreetingProviders(vm: GreetingViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val providers = settings.providers.filterIsInstance<ProviderSetting.ApiKey>()
        .sortedByDescending { it.hasConnection() }
    val state = rememberLazyListState()
    val sheet = rememberMochiSheetState()
    var draft by remember { mutableStateOf<ProviderSetting.ApiKey?>(null) }
    fun edit(provider: ProviderSetting.ApiKey) {
        draft = if (provider.hasConnection()) provider else provider.copyProvider(enabled = true) as ProviderSetting.ApiKey
        sheet.show()
    }

    val header = stringResource(R.string.greeting_ai_providers)
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().mochiSheetBackdrop(sheet).mochiScrollFadeMask(state),
        contentPadding = PaddingValues(horizontal = MochiDefaults.PageHorizontalPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        item { GreetingHeading(R.string.greeting_title_ai, R.string.greeting_ai_subtitle) }
        if (Status.SaveFailed in vm.status.values) {
            item { Text(stringResource(R.string.workspace_detail_settings_save_failed)) }
        }
        item {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.greeting_ai_custom_key),
                    subtitle = stringResource(R.string.greeting_ai_custom_desc),
                    onClick = { edit(ProviderSetting.OpenAI(name = "")) },
                    leading = { MochiLucideIcon("plus") },
                    chevron = true,
                )
            }
        }
        mochiListSection(key = "providers", header = header) {
            rows(providers, key = { it.id.toString() }) { provider ->
                val configured = provider.hasConnection()
                val status = vm.status[provider.id]
                MochiListRow(
                    title = provider.name,
                    subtitle = stringResource(when {
                        status == Status.DiscoveryFailed -> R.string.greeting_ai_discovery_failed
                        configured -> R.string.greeting_ai_configured
                        else -> R.string.greeting_ai_not_configured
                    }),
                    onClick = { edit(provider) },
                    loading = status == Status.Loading,
                    enabled = status != Status.Loading,
                    chevron = !configured,
                    trailing = if (!configured) null else ({
                        MochiSwitch(
                            checked = provider.enabled,
                            enabled = status != Status.Loading,
                            onCheckedChange = { vm.setEnabled(provider.id, it) },
                        )
                    }),
                )
            }
        }
    }
    MochiSheet(state = sheet, onDismiss = { draft = null }) {
        val current = draft ?: return@MochiSheet
        MochiLazySheetScaffold(
            header = {
                MochiSheetHeader(
                    title = if (current.builtIn) current.name else stringResource(R.string.greeting_ai_custom_key),
                    actions = {
                        MochiBarIconButton(onClick = sheet::hide) {
                            MochiLucideIcon("x", contentDescription = stringResource(R.string.khatkit_close))
                        }
                    },
                )
            },
        ) {
            item { ProviderConfigure(current) { draft = it as ProviderSetting.ApiKey } }
            item {
                MochiButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = current.name.isNotBlank() && current.hasConnection() &&
                        vm.status[current.id] != Status.Loading,
                    onClick = {
                        vm.save(current)
                        sheet.hide()
                    },
                ) { Text(stringResource(R.string.greeting_ai_save)) }
            }
        }
    }
}
