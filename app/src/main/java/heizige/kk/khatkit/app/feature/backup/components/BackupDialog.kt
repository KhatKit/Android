package heizige.kk.khatkit.app.feature.backup.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import kotlin.system.exitProcess

@Composable
fun BackupDialog(visible: Boolean) {
    MochiDialog(
        visible = visible,
        onDismissRequest = {},
        dismissOnBack = false,
        title = stringResource(R.string.backup_page_restart_app),
        message = stringResource(R.string.backup_page_restart_desc),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.backup_page_restart_app),
                role = MochiDialogActionRole.Primary,
                onClick = { exitProcess(0) },
            ),
        ),
    )
}
