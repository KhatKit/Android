package heizige.kk.khatkit.app.feature.backup

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.persistentListOf
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.backup.components.BackupDialog
import heizige.kk.khatkit.app.feature.backup.components.LocalBackupTabActive
import heizige.kk.khatkit.app.feature.backup.tabs.ImportExportTab
import heizige.kk.khatkit.app.feature.backup.tabs.ReminderTab
import heizige.kk.khatkit.app.feature.backup.tabs.S3Tab
import heizige.kk.khatkit.app.feature.backup.tabs.WebDavTab
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import ui.feice.mochi.basic.MochiTabRow

@Composable
fun BackupPage(vm: BackupViewModel = hiltViewModel()) {
    val pagerState = rememberPagerState { 4 }
    var showRestartDialog by rememberSaveable { mutableStateOf(false) }
    val tabs: @Composable () -> Unit = {
        MochiTabRow(
            tabs = persistentListOf(
                stringResource(R.string.backup_page_import_export),
                stringResource(R.string.backup_page_webdav_backup),
                stringResource(R.string.backup_page_s3_backup),
                stringResource(R.string.backup_page_reminder),
            ),
            state = pagerState,
            scrollable = true,
        )
    }
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        // Keep in-flight backup/import scopes and each tab's scroll position alive.
        beyondViewportPageCount = 3,
    ) { page ->
        CompositionLocalProvider(LocalBackupTabActive provides (page == pagerState.currentPage)) {
            when (page) {
                0 -> ImportExportTab(vm, { showRestartDialog = true }, tabs)
                1 -> WebDavTab(vm, { showRestartDialog = true }, tabs)
                2 -> S3Tab(vm, { showRestartDialog = true }, tabs)
                3 -> ReminderTab(vm, tabs)
            }
        }
    }
    BackupDialog(visible = showRestartDialog)
}
