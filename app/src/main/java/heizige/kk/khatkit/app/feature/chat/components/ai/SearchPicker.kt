package heizige.kk.khatkit.app.feature.chat.components.ai

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.shape.MochiCapsule
import heizige.kk.khatkit.uikit.mochi.KkSurface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.provider.BuiltInTools
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.findProvider
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.core.ui.components.ui.ToggleSurface
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.settings.SearchAbilityTagLine
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowBack
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import heizige.kk.khatkit.app.core.ui.icons.ai.searchInsights
import heizige.kk.khatkit.app.core.ui.icons.settings.settings as settingsIcon
import heizige.kk.khatkit.app.core.ui.icons.utility.travelExplore
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiTheme

enum class SearchMode {
    OFF,
    LOCAL,
    BUILT_IN,
}

@Composable
fun SearchPickerButton(
    enableSearch: Boolean,
    settings: Settings,
    modifier: Modifier = Modifier,
    onUpdateSearchMode: (SearchMode) -> Unit,
    onUpdateSearchRepository: (Int) -> Unit,
    model: Model?,
    chip: Boolean = false,
    /** 自定义入口，参数依次为修饰符、启用状态和打开选择器的回调。 */
    button: (@Composable (Modifier, Boolean, () -> Unit) -> Unit)? = null,
) {
    var showSearchPicker by remember { mutableStateOf(false) }
    val currentService = settings.searchServices.getOrNull(settings.searchServiceSelected)
    val checked = enableSearch || model?.tools?.contains(BuiltInTools.Search) == true
    val context = LocalContext.current
    val iconContent: @Composable (Dp) -> Unit = { iconSize ->
        Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
            if (model?.tools?.contains(BuiltInTools.Search) == true) {
                Icon(searchInsights, contentDescription = stringResource(R.string.use_web_search))
            } else if (enableSearch && currentService != null) {
                AutoAIIcon(name = currentService.localizedDisplayName(context), color = Color.Transparent)
            } else {
                Icon(search, contentDescription = stringResource(R.string.use_web_search))
            }
        }
    }
    if (button != null) {
        button(modifier, checked) { showSearchPicker = true }
    } else if (chip) {
        KkSurface(
            onClick = { showSearchPicker = true },
            modifier = modifier,
            shape = MochiCapsule,
            color = Color.Transparent,
            contentColor = if (checked) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
            border =
                BorderStroke(
                    1.dp,
                    if (checked) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                iconContent(18.dp)
                Text(stringResource(R.string.search_picker_search), style = MochiTheme.textStyles.body)
            }
        }
    } else {
        ToggleSurface(modifier = modifier, checked = checked, onClick = { showSearchPicker = true }) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                iconContent(24.dp)
            }
        }
    }

    val sheet = rememberMochiSheetState()
    val navigator = rememberMochiNavigator("search.options")
    LaunchedEffect(showSearchPicker) {
        if (showSearchPicker) {
            navigator.popTo(0)
            sheet.show()
        } else {
            sheet.hide()
        }
    }
    MochiSheet(state = sheet, navigator = navigator, onDismiss = { showSearchPicker = false }) {
        MochiNavHost(navigator = navigator) { route ->
            val root = route == "search.options"
            KkSheetScaffold(
                modifier = Modifier.fillMaxSize(),
                scrollable = root,
                header = {
                    KkSheetHeader(
                        title = stringResource(if (root) R.string.search_picker_title else R.string.search_picker_select_provider),
                        navigationIcon = {
                            MochiBarIconButton(
                                onClick = { if (root) sheet.hide() else navigator.pop() },
                                navId = "sheet.leading",
                                contentKey = if (root) "x" else "arrow-left",
                            ) {
                                Icon(
                                    if (root) close else arrowBack,
                                    contentDescription = stringResource(if (root) R.string.khatkit_close else R.string.back),
                                )
                            }
                        },
                    )
                },
            ) {
                if (root) {
                    SearchPicker(
                        enableSearch = enableSearch,
                        settings = settings,
                        model = model,
                        onUpdateSearchMode = onUpdateSearchMode,
                        onSelectProvider = { navigator.push("search.providers") },
                        onDismiss = { sheet.hide() },
                    )
                } else {
                    SearchProviderPicker(
                        settings = settings,
                        onUpdateSearchRepository = { index ->
                            onUpdateSearchRepository(index)
                            navigator.pop()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchPicker(
    enableSearch: Boolean,
    settings: Settings,
    model: Model?,
    onUpdateSearchMode: (SearchMode) -> Unit,
    onSelectProvider: () -> Unit,
    onDismiss: () -> Unit,
) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val provider = model?.findProvider(settings.providers)
    val supportsBuiltInSearch = provider is ProviderSetting.Google || provider is ProviderSetting.OpenAI && provider.useResponseApi
    val hasBuiltInSearchEnabled = model?.tools?.contains(BuiltInTools.Search) == true
    val showModelSearch = model != null && (supportsBuiltInSearch || hasBuiltInSearchEnabled)
    val isLocalSearchSelected = enableSearch && !hasBuiltInSearchEnabled

    Column(verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing)) {
        MochiListSection {
            MochiListRow(
                title = stringResource(R.string.search_picker_local_title),
                subtitle = stringResource(R.string.search_picker_local_description),
                leading = { Icon(travelExplore, contentDescription = null) },
                checked = isLocalSearchSelected,
                onClick = { onUpdateSearchMode(if (isLocalSearchSelected) SearchMode.OFF else SearchMode.LOCAL) },
            )
            if (showModelSearch) {
                MochiListRow(
                    title = stringResource(R.string.search_picker_model_title),
                    subtitle = stringResource(R.string.search_picker_model_description),
                    leading = { Icon(searchInsights, contentDescription = null) },
                    checked = hasBuiltInSearchEnabled,
                    onClick = { onUpdateSearchMode(if (hasBuiltInSearchEnabled) SearchMode.OFF else SearchMode.BUILT_IN) },
                )
            }
            MochiListRow(
                title = stringResource(R.string.search_picker_turn_off),
                checked = !enableSearch && !hasBuiltInSearchEnabled,
                onClick = { onUpdateSearchMode(SearchMode.OFF) },
            )
        }
        MochiListSection {
            if (isLocalSearchSelected) {
                MochiListRow(
                    title = stringResource(R.string.search_picker_select_provider),
                    subtitle = settings.searchServices.getOrNull(settings.searchServiceSelected)?.localizedDisplayName(context),
                    chevron = true,
                    onClick = onSelectProvider,
                )
            }
            MochiListRow(
                title = stringResource(R.string.setting_page_search_title),
                leading = { Icon(settingsIcon, contentDescription = null) },
                chevron = true,
                onClick = {
                    onDismiss()
                    nav.navigate(Screen.SettingSearch)
                },
            )
        }
    }
}

@Composable
private fun SearchProviderPicker(settings: Settings, onUpdateSearchRepository: (Int) -> Unit) {
    val context = LocalContext.current
    LazyColumn(modifier = Modifier.fillMaxSize(), flingBehavior = MochiScrollDefaults.flingBehavior()) {
        mochiListSection("search.providers") {
            rows(settings.searchServices.size) { index ->
                val service = settings.searchServices[index]
                MochiListRow(
                    title = service.localizedDisplayName(context),
                    leading = { AutoAIIcon(name = service.localizedDisplayName(context), modifier = Modifier.size(24.dp)) },
                    checked = settings.searchServiceSelected == index,
                    status = { SearchAbilityTagLine(options = service) },
                    onClick = { onUpdateSearchRepository(index) },
                )
            }
        }
    }
}
