package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import heizige.kk.khatkit.app.core.data.ai.tools.AgentFolder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import heizige.kk.khatkit.app.core.data.ai.tools.AgentDevicePolicy
import heizige.kk.khatkit.app.core.data.ai.tools.AgentLibraries
import heizige.kk.khatkit.app.core.data.ai.tools.inspectLibraries
import heizige.kk.khatkit.app.core.data.ai.tools.DeviceGrant
import heizige.kk.khatkit.app.core.data.ai.tools.GeneratedCardRepository
import heizige.kk.khatkit.app.core.data.ai.tools.LocalInstallation
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.core.data.ai.tools.launchIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiListTextFieldRow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint
import heizige.kk.khatkit.app.core.ui.components.permission.rootStatusDescription
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.bridge.impl.AccessibilityBridgeHolder
import heizige.kk.khatkit.bridge.impl.RootBridgeImpl
import heizige.kk.khatkit.bridge.impl.RootCheck
import heizige.kk.khatkit.bridge.impl.ShizukuPermission
import heizige.kk.khatkit.card.CardStrings
import heizige.kk.khatkit.engine.LuaRuntimeManager
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.LocalMochiListItemSpacing
import ui.feice.mochi.list.mochiListSection

@Composable
internal fun AssistantCapabilitiesTab(vm: AssistantDetailViewModel, id: String) {
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val cards by vm.cardCapabilities.collectAsStateWithLifecycle()
    val nav = LocalNavController.current
    val context = LocalContext.current
    val policy = remember(assistant.id) { AgentDevicePolicy(context, assistant.id) }
    var grants by remember(policy) { mutableStateOf(policy.read()) }
    var savedLaunch by remember(policy) { mutableStateOf(policy.launchException()) }
    var launchPackage by remember(policy) { mutableStateOf("") }
    var launchError by remember(policy) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var libraries by remember(id) { mutableStateOf(AgentLibraries("unknown", "unknown")) }
    val provider = rememberAppEntryPoint().khatKitToolProvider()
    val localOwner = policy.localOwner()
    val repository = remember(localOwner, context) {
        GeneratedCardRepository(context.noBackupFilesDir.resolve("agent-local/$localOwner"))
    }
    var installations by remember(repository) { mutableStateOf(emptyList<LocalInstallation>()) }
    var refreshing by remember(repository) { mutableStateOf(false) }
    var updateFailed by remember(repository) { mutableStateOf(false) }
    var refresh by remember(repository) { mutableStateOf(0) }
    val localToolsHeader = stringResource(R.string.agent_private_tools)
    val localToolsFooter = stringResource(if (updateFailed) R.string.agent_private_changed else R.string.agent_private_note)
    val showPrivateTools = BuildConfig.KHATKIT_AGENT_PRIVATE_TOOLS && assistant.id.toString() == id
    LaunchedEffect(repository, showPrivateTools, refresh) {
        if (showPrivateTools) installations = withContext(Dispatchers.IO) { repository.list() }
    }
    val folder = remember(assistant.id, context) { AgentFolder(context, assistant.id) }
    var selected by remember(folder) { mutableStateOf(folder.grant()) }
    var failed by remember(folder) { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && assistant.id.toString() == id) {
            failed = runCatching { folder.select(uri) }.isFailure
            selected = folder.grant()
        }
    }
    LifecycleResumeEffect(vm, policy) {
        refresh++
        grants = policy.read()
        savedLaunch = policy.launchException()
        vm.refreshCapabilities()
        val inspection = scope.launch {
            libraries = withContext(Dispatchers.IO) {
                inspectLibraries(LuaRuntimeManager(context, { provider.hubBaseUrl }), verifyCache = true)
            }
        }
        onPauseOrDispose { inspection.cancel() }
    }
    CapabilitiesList {
        item {
            MochiListSection(footer = stringResource(R.string.assistant_capabilities_authorization)) {
                MochiListRow(
                    title = stringResource(R.string.assistant_page_tab_local_tools),
                    onClick = { nav.navigate(Screen.AssistantLocalTool(id)) }, chevron = true,
                )
                MochiListRow(
                    title = stringResource(R.string.setting_mcp_client_title),
                    onClick = { nav.navigate(Screen.AssistantMcp(id)) }, chevron = true,
                )
                MochiListRow(
                    title = stringResource(R.string.assistant_cloud_discovery),
                    subtitle = stringResource(R.string.assistant_cloud_discovery_desc),
                    trailing = {
                        KkSwitch(
                            checked = assistant.enableCloudCardDiscovery,
                            onCheckedChange = { vm.update(assistant.copy(enableCloudCardDiscovery = it)) },
                        )
                    },
                )
            }
        }
        if (assistant.id.toString() == id) item("runtime") {
            AssistantRuntimeSection(vm, assistant, libraries)
        }
        if (assistant.id.toString() == id) item("phone_folder") {
            MochiListSection(footer = stringResource(if (failed) R.string.agent_folder_failed else R.string.agent_folder_note)) {
                MochiListRow(
                    title = stringResource(R.string.agent_folder_pick),
                    subtitle = selected?.label,
                    chevron = true,
                    onClick = { pick.launch(null) },
                )
                if (selected != null) MochiListRow(
                    title = stringResource(R.string.agent_folder_revoke),
                    onClick = {
                        folder.revoke()
                        selected = null
                        failed = false
                    },
                )
            }
        }
        if (assistant.id.toString() == id) item("device_grants") {
            val status = rememberPhoneStatus()
            MochiListSection(
                header = stringResource(R.string.agent_devices),
                footer = stringResource(R.string.agent_device_notice),
            ) {
                DeviceGrant.entries.forEach { grant ->
                    MochiListRow(
                        title = stringResource(grant.title),
                        subtitle = when (grant) {
                            DeviceGrant.ROOT -> rootStatusDescription(status.root)
                            DeviceGrant.LUA -> stringResource(luaStatusResource(libraries.lua))
                            DeviceGrant.ACCESSIBILITY -> stringResource(if (status.accessibility)
                                R.string.agent_service_connected else R.string.agent_service_offline)
                            DeviceGrant.SHIZUKU -> status.shizuku?.let { stringResource(it) }
                            else -> null
                        },
                        trailing = {
                            KkSwitch(checked = grant in grants, onCheckedChange = { enabled ->
                                grants = if (enabled) grants + grant else grants - grant
                                policy.save(grants)
                                savedLaunch = policy.launchException()
                            })
                        },
                    )
                }
                MochiListRow(
                    title = stringResource(R.string.setting_page_permissions),
                    subtitle = stringResource(R.string.agent_phone_permissions),
                    onClick = { nav.navigate(Screen.SettingPermissions) },
                    chevron = true,
                )
            }
        }
        if (DeviceGrant.APPS in grants && assistant.id.toString() == id) item("launch_exception") {
            MochiListSection(
                header = stringResource(R.string.agent_launch_exception),
                footer = stringResource(if (launchError) R.string.agent_launch_unavailable else R.string.agent_launch_note),
            ) {
                val current = savedLaunch
                if (current != null) {
                    MochiListRow(
                        title = stringResource(R.string.agent_launch_revoke),
                        subtitle = current.substringBefore(':'),
                        onClick = {
                            policy.revokeLaunch()
                            savedLaunch = null
                            launchPackage = ""
                            launchError = false
                        },
                    )
                } else {
                    MochiListTextFieldRow(
                        label = stringResource(R.string.agent_launch_package),
                        value = launchPackage,
                        singleLine = true,
                        onValueChange = { launchPackage = it.take(255); launchError = false },
                    )
                    MochiListRow(
                        title = stringResource(R.string.agent_launch_allow),
                        subtitle = launchPackage.trim().takeIf { it.isNotBlank() },
                        onClick = {
                            val target = launchPackage.trim()
                            val revision = policy.revision()
                            scope.launch {
                                val checked = withContext(Dispatchers.IO) { context.launchIdentity(target) }
                                if (assistant.id.toString() == id && launchPackage.trim() == target &&
                                    revision == policy.revision() && DeviceGrant.APPS in policy.read()) {
                                    launchError = checked == null
                                    if (checked != null) {
                                        policy.allowLaunch(checked)
                                        savedLaunch = checked
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
        if (showPrivateTools && installations.isNotEmpty()) mochiListSection(
            key = "private_tools",
            header = localToolsHeader,
            footer = localToolsFooter,
        ) {
            val visible = installations
            rows(count = visible.size) { index ->
                val state = visible[index]
                val tool = state.current
                MochiListRow(
                    title = "local__${tool.name}",
                    subtitle = "${tool.language} ${tool.version}\n${tool.purpose}",
                    trailing = {
                        KkSwitch(checked = state.enabled, enabled = !refreshing, onCheckedChange = { enabled ->
                            if (!refreshing) {
                                refreshing = true
                                scope.launch {
                                    try {
                                        updateFailed = withContext(Dispatchers.IO) {
                                            runCatching {
                                                check(policy.localOwner() == localOwner)
                                                repository.setEnabled(state, enabled)
                                            }.isFailure
                                        }
                                        refresh++
                                    } finally {
                                        refreshing = false
                                    }
                                }
                            }
                        })
                    },
                )
            }
        }
        item {
            MochiListSection(
                header = stringResource(R.string.assistant_ai_cards),
                footer = stringResource(R.string.assistant_ai_cards_desc),
            ) {
                cards.forEach { capability ->
                    val card = capability.card
                    val name = card.manifest.name
                    val checked = assistant.enabledCardNames?.contains(name) ?: true
                    val strings = CardStrings(card.manifest, listOf("zh-CN", "en"))
                    val readiness = when {
                        capability.checkFailed -> stringResource(R.string.assistant_capability_check_failed)
                        capability.missingBridges.isNotEmpty() -> stringResource(
                            R.string.assistant_capability_missing_bridges, capability.missingBridges.joinToString(", "),
                        )
                        capability.missingPackages.isNotEmpty() -> stringResource(
                            R.string.assistant_capability_missing_packages, capability.missingPackages.joinToString(", "),
                        )
                        capability.needsLua -> stringResource(R.string.assistant_capability_lua)
                        else -> stringResource(R.string.assistant_capability_ready)
                    }
                    MochiListRow(
                        title = strings.name.ifBlank { name },
                        subtitle = stringResource(R.string.assistant_capability_installed, card.manifest.version) + "\n" +
                            strings.description + "\n" + readiness,
                        trailing = {
                            KkSwitch(
                                checked = checked,
                                onCheckedChange = {
                                    vm.update(assistant.copy(enabledCardNames = selectedCardsAfterToggle(
                                        assistant.enabledCardNames, cards.map { it.card.manifest.name }.toSet(), name, it,
                                    )))
                                },
                            )
                        },
                    )
                }
                MochiListRow(
                    title = stringResource(R.string.ai_extensions_add),
                    onClick = { nav.navigate(Screen.ExploreMarket) }, chevron = true,
                )
                MochiListRow(
                    title = stringResource(R.string.extensions_page_title),
                    onClick = { nav.navigate(Screen.Extensions) }, chevron = true,
                )
            }
        }
    }
}

private data class PhoneStatus(val root: RootCheck, val accessibility: Boolean, val shizuku: Int?)

internal fun shizukuStatusResource(connected: Boolean, authorization: String) = when {
    !connected -> R.string.agent_service_offline
    authorization == "granted" -> R.string.agent_service_granted
    authorization == "not_granted" -> R.string.agent_service_not_granted
    else -> R.string.agent_service_unknown
}

/** Only poll while the settings section is visible. No permission prompts or su probes. */
@Composable
private fun rememberPhoneStatus(): PhoneStatus {
    val provider = rememberAppEntryPoint().khatKitToolProvider()
    val scope = rememberCoroutineScope()
    var status by remember(provider) {
        mutableStateOf(PhoneStatus(RootBridgeImpl.passive(provider.enableRoot),
            AccessibilityBridgeHolder.current() != null, null))
    }
    LifecycleResumeEffect(provider) {
        val job = scope.launch {
            while (true) {
                val shizuku = withContext(Dispatchers.IO) {
                    val connected = ShizukuPermission.isAvailable()
                    shizukuStatusResource(connected, if (connected) ShizukuPermission.authorization() else "unknown")
                }
                status = PhoneStatus(RootBridgeImpl.passive(provider.enableRoot),
                    AccessibilityBridgeHolder.current() != null, shizuku)
                kotlinx.coroutines.delay(3_000)
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    return status
}

@Composable
private fun CapabilitiesList(content: LazyListScope.() -> Unit) {
    CompositionLocalProvider(LocalMochiListItemSpacing provides MochiListDefaults.SectionSpacing) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = MochiListDefaults.RowPadding),
            verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            content = content,
        )
    }
}
