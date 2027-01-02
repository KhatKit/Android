package heizige.kk.khatkit.app.feature.workspace

import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.repository.MoonBitOperation
import heizige.kk.khatkit.workspace.MoonBitPackage
import heizige.kk.khatkit.workspace.MoonBitStage
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun WorkspaceMoonBitPanel(
    workspace: WorkspaceEntity, state: WorkspaceDetailViewModel.MoonState,
    vm: WorkspaceDetailViewModel, onPick: () -> Unit,
) {
    val installed = state.installation
    val image = MoonBitPackage.entries.find { it.abi == Build.SUPPORTED_ABIS.firstOrNull() }
    var prompt by remember(workspace, installed) { mutableStateOf<MoonBitOperation?>(null) }
    val browser = LocalUriHandler.current
    var linkError by remember { mutableStateOf(false) }
    val footer = when {
        state.error != null -> stringResource(state.error)
        linkError -> stringResource(R.string.moon_setup_link_error)
        installed?.incomplete == true -> stringResource(R.string.moon_setup_interrupted)
        installed != null -> stringResource(R.string.moon_setup_scope)
        image == null -> stringResource(R.string.agent_linux_unsupported)
        else -> stringResource(R.string.moon_setup_help, image.machine)
    }
    MochiListSection(header = stringResource(R.string.moon_setup_title, MoonBitPackage.VERSION), footer = footer) {
        if (state.stage != null) {
            MochiListRow(title = stringResource(when (state.stage) {
                MoonBitStage.CHECKSUM -> R.string.moon_setup_check
                MoonBitStage.EXTRACT -> R.string.moon_setup_extract
                MoonBitStage.BUILD -> R.string.moon_setup_build
                MoonBitStage.VALIDATE -> R.string.moon_setup_validate
            }))
            MochiListRow(title = stringResource(R.string.cancel), onClick = { vm.cancelSetup() })
        } else if (installed?.incomplete == true) {
            MochiListRow(title = stringResource(R.string.moon_setup_cleanup), onClick = { prompt = MoonBitOperation.REMOVE })
        } else if (installed != null) {
            MochiListRow(
                title = stringResource(if (installed.enabled) R.string.moon_setup_disable else R.string.moon_setup_enable),
                subtitle = stringResource(if (installed.enabled) R.string.moon_setup_active else R.string.moon_setup_inactive),
                onClick = { prompt = if (installed.enabled) MoonBitOperation.DISABLE else MoonBitOperation.ENABLE },
            )
            if (!installed.enabled) MochiListRow(
                title = stringResource(R.string.moon_setup_remove), onClick = { prompt = MoonBitOperation.REMOVE },
            )
        } else if (image != null) {
            MochiListRow(title = stringResource(R.string.moon_setup_pick), chevron = true,
                onClick = { prompt = MoonBitOperation.INSTALL })
            for ((label, url) in listOf(R.string.moon_setup_compiler to image.compilerUrl, R.string.moon_setup_core to MoonBitPackage.coreUrl)) {
                MochiListRow(title = stringResource(label), subtitle = url.substringAfterLast('/').replace("%2B", "+"),
                    chevron = true, onClick = { linkError = runCatching { browser.openUri(url) }.isFailure })
            }
        } else MochiListRow(title = stringResource(R.string.agent_linux_unsupported))
    }
    MochiDialog(
        visible = prompt != null,
        title = stringResource(R.string.moon_setup_title, MoonBitPackage.VERSION),
        message = stringResource(when (prompt) {
            MoonBitOperation.REMOVE -> if (installed?.incomplete == true) R.string.moon_setup_cleanup_confirm
                else R.string.moon_setup_remove_confirm
            MoonBitOperation.DISABLE -> R.string.moon_setup_disable_confirm
            else -> R.string.moon_setup_verify_confirm
        }, workspace.name),
        onDismissRequest = { prompt = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel) { prompt = null },
            MochiDialogAction(stringResource(R.string.confirm)) {
                val action = prompt
                prompt = null
                if (action == MoonBitOperation.INSTALL) onPick()
                else if (action != null) vm.manageMoon(workspace, installed, action)
            },
        ),
    )
}
