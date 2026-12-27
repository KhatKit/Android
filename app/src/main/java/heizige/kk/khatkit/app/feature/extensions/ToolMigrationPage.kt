package heizige.kk.khatkit.app.feature.extensions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

/** Legacy catalogue and pinned shortcuts explain their destination without executing a card. */
@Composable
fun ToolMigrationPage(name: String = "") {
    val nav = LocalNavController.current
    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.tool_migration_title),
        navigationIcon = { MochiBackButton(onClick = { nav.popBackStack() }) },
    ) {
        item {
            MochiListSection(footer = stringResource(R.string.tool_migration_description, name)) {
                MochiListRow(
                    title = stringResource(R.string.extensions_page_title),
                    onClick = { nav.navigate(Screen.Extensions) }, chevron = true,
                )
                MochiListRow(
                    title = stringResource(R.string.assistant_page_title),
                    onClick = { nav.navigate(Screen.Assistant) }, chevron = true,
                )
            }
        }
    }
}
