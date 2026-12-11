package heizige.kk.khatkit.app.feature.backup.components

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

internal val LocalBackupTabActive = staticCompositionLocalOf { true }

/** Each pager page owns its lazy scroll position and one set of scaffold insets. */
@Composable
internal fun BackupTabScaffold(
    tabs: @Composable () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.backup_page_title),
        modifier = Modifier.imePadding(),
        // Retained pager pages must not register multiple "mochi.back" sources.
        navigationIcon = if (LocalBackupTabActive.current) { { BackButton() } } else null,
        searchBar = tabs,
        content = content,
    )
}
