package heizige.kk.khatkit.uikit.mochi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.uikit.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiTabBar
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.theme.MochiTheme
import androidx.compose.material3.Icon

/** 兼容旧调用形态；输入、清空、取消、材质和动效统一由 MochiSearchBar 提供。 */
@Composable
fun Md3SearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.khatkit_market_search),
    active: Boolean = false,
    onActiveChange: ((Boolean) -> Unit)? = null,
    enabled: Boolean = true,
    trailingIcon: @Composable (() -> Unit)? = null,
    expandedContent: @Composable () -> Unit = {},
    cancelLabel: String? = null,
    showResultsWhenEmpty: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MochiSearchBar(
                query = value,
                onQueryChange = onValueChange,
                placeholder = placeholder,
                cancelText = cancelLabel ?: stringResource(R.string.khatkit_action_cancel),
                enabled = enabled,
                onFocusChange = { onActiveChange?.invoke(it.isFocused) },
                onCancel = { onActiveChange?.invoke(false) },
                modifier = Modifier.weight(1f),
                height = 44.dp,
            )
            trailingIcon?.invoke()
        }
        if (active || value.isNotEmpty() || showResultsWhenEmpty) {
            expandedContent()
        }
    }
}

/** sheet 内的搜索宿主：Mochi 侧目前只需要提供作用域，行为由调用方 content 决定。 */
@Composable
fun MochiSearchSheetHost(content: @Composable () -> Unit) {
    content()
}

/** 叠层骨架：顶/底栏作为图层叠在内容上（BoxScope，调用方自己 align）。 */
@Composable
fun MochiOverlayScaffold(
    modifier: Modifier = Modifier,
    /** 旧 LayerBackdrop：只收不用，毛玻璃由 P6 的 MochiGlassSurface 接手。 */
    backdrop: Any? = null,
    contentInsetTop: Dp = 0.dp,
    contentInsetBottom: Dp = 0.dp,
    topBar: @Composable BoxScope.() -> Unit = {},
    bottomBar: @Composable BoxScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().background(MochiTheme.colorScheme.background)) {
        Box(modifier = Modifier.fillMaxSize().padding(top = contentInsetTop, bottom = contentInsetBottom)) {
            content()
        }
        topBar()
        bottomBar()
    }
}

/** 底部导航项（对应旧 Kedge 导航项的字段）。 */
class MochiNavigationItem<T>(
    val key: T,
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
)

/** 底部导航栏：转 Mochi 的 MochiTabBar。 */
@Composable
fun <T> MochiNavigationBar(
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    navigationItems: List<MochiNavigationItem<T>>,
    modifier: Modifier = Modifier,
    onReselect: ((T) -> Unit)? = null,
    floating: Boolean = false,
    /** 去掉底栏自己的玻璃/纯色底板：只留图标与选中块，适合浮在页面内容上的卡片整页。 */
    transparentBackground: Boolean = false,
    /**
     * 底栏底色直接用页面底色（[MochiTheme.colorScheme.surface]），也不画投影：
     * 浮在内容上但看不出独立底板、不会出现一块"黑底"，内容也不会从图标下面穿过去。
     */
    pageBackground: Boolean = false,
) {
    if (navigationItems.isEmpty()) return
    val selectedIndex = navigationItems.indexOfFirst { it.key == selectedItem }.coerceAtLeast(0)
    // 标签样式跟设置「外观 → 导航栏」走：app 的底部导航栏、带 UI 的卡片（KhatKitPage
    // 里渲染的自绘弹层）共用同一份 KkNavBarStyle，卡片 UI 也接受设置里的控制。
    val labelStyle = LocalKkNavBarStyle.current.labelStyle
    val behavior = when (labelStyle) {
        NavBarLabelStyle.LABELS -> MochiTabBarDefaults.behavior()
        NavBarLabelStyle.SELECTED -> MochiTabBarDefaults.iconOnlyBehavior(selectedLabelOnly = true)
        NavBarLabelStyle.ICONS -> MochiTabBarDefaults.iconOnlyBehavior()
    }
    MochiTabBar(
        selectedIndex = selectedIndex,
        onSelect = { index ->
            val item = navigationItems.getOrNull(index) ?: return@MochiTabBar
            if (!item.enabled) return@MochiTabBar
            if (index == selectedIndex) onReselect?.invoke(item.key) else onItemSelected(item.key)
        },
        items = persistentListOf(
            *navigationItems.map { item ->
                MochiTabItem(
                    label = item.label,
                    icon = { tint: Color ->
                        item.icon?.let { Icon(imageVector = it, contentDescription = item.label, tint = tint) }
                    },
                )
            }.toTypedArray(),
        ),
        behavior = behavior,
        colors = when {
            transparentBackground -> {
                // 透明胶囊连投影一起透明：MochiTabBar 是先垫一层投影再画容器，
                // 容器透明时投影会透出来，变成一整块暗色圆角方块（即"黑色背景"）。
                MochiTabBarDefaults.colors(
                    container = Color.Transparent,
                    shadow = Color.Transparent,
                )
            }
            pageBackground -> {
                // 和页面同一个底色：看不出底板，也不会因为投影/容器色不同变成一块黑。
                MochiTabBarDefaults.colors(
                    container = MochiTheme.colorScheme.surface,
                    shadow = Color.Transparent,
                )
            }
            else -> MochiTabBarDefaults.colors(shadow = Color.Transparent)
        },
        material = if (transparentBackground || pageBackground) null else rememberNavigationBarMaterial(),
        modifier = if (floating) {
            modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        } else {
            modifier
        },
    )
}
