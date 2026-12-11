package heizige.kk.khatkit.app.feature.tools

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.navigation.mochiNavSource
import ui.feice.mochi.theme.MochiDefaults

/** 内置工具入口常驻，间距与按下反馈由 Mochi 列表统一提供。 */
@Composable
internal fun ToolCatalogueWidget(modifier: Modifier = Modifier, enabled: Boolean = true) {
    val nav = LocalKkNavController.current
    MochiListCard(
        modifier.fillMaxWidth().mochiNavSource(
            TOOL_CATALOGUE_SOURCE,
            MochiListDefaults.SectionCorner,
            MochiDefaults.groupedContainer(),
        ),
    ) {
        MochiListRow(
            title = stringResource(R.string.tools_widget_title),
            modifier = Modifier.fillMaxSize(),
            subtitle = stringResource(R.string.tools_widget_subtitle),
            onClick = nav?.takeIf { enabled }?.let { { it.navigate(Screen.ToolCatalogue, source = TOOL_CATALOGUE_SOURCE) } },
            leading = { MochiIonicon("apps", size = MochiListDefaults.SymbolWidth) },
            leadingStyle = MochiListLeadingStyle.Symbol,
            chevron = true,
        )
    }
}
