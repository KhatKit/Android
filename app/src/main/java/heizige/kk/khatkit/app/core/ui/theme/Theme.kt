package heizige.kk.khatkit.app.core.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.ExperimentalMaterial3Api
import ui.feice.mochi.effect.glow.mochiPressIndication
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import heizige.kk.khatkit.app.core.data.datastore.MochiWidthRange
import heizige.kk.khatkit.app.core.ui.shell.LocalAppLayout
import heizige.kk.khatkit.app.core.ui.shell.LocalAppNavigation
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.mochiGlassMaterials
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.anim.LocalMochiReduceMotion
import ui.feice.mochi.theme.DefaultKeyColor
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiScrollEdge
import ui.feice.mochi.basic.LocalMochiSheetPresentation
import ui.feice.mochi.basic.MochiSheetPresentation
import ui.feice.mochi.utils.LocalMochiHapticProfile
import ui.feice.mochi.theme.LocalMochiControlPalette
import ui.feice.mochi.basic.LocalMochiControlStyle
import ui.feice.mochi.list.LocalMochiSegmentedLists
import ui.feice.mochi.m3.M3ControlStyle
import ui.feice.mochi.theme.LocalMochiTonalSurfaces
import ui.feice.mochi.theme.MochiGraphics
import ui.feice.mochi.theme.LocalMochiIconProvider
import ui.feice.mochi.icons.MochiLucide
import ui.feice.mochi.theme.defaultTextStyles
import ui.feice.mochi.theme.withSerifDisplay
import ui.feice.mochi.ios.iosColorScheme
import ui.feice.mochi.ios.iosControlPalette
import ui.feice.mochi.nothing.nothingColorScheme
import ui.feice.mochi.nothing.nothingControlPalette
import ui.feice.mochi.navigation.LocalMochiPredictiveBack
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.ThemeController
import ui.feice.mochi.theme.animateMochiColorScheme
import ui.feice.mochi.effect.content.MochiThemeRevealHost
import ui.feice.mochi.effect.content.MochiThemeRevealState
import ui.feice.mochi.effect.content.rememberMochiThemeRevealState
import ui.feice.mochi.effect.content.revealIfShadeChanges
import androidx.compose.runtime.staticCompositionLocalOf
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import heizige.kk.khatkit.app.core.data.datastore.MochiAppearance
import heizige.kk.khatkit.app.core.ui.hooks.rememberCurrentColorMode
import heizige.kk.khatkit.app.core.ui.hooks.rememberUserSettingsState
import heizige.kk.khatkit.uikit.mochi.KkNavBarStyle
import heizige.kk.khatkit.uikit.mochi.LocalKkEffectsEnabled
import heizige.kk.khatkit.uikit.mochi.LocalKkReduceMotion
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import heizige.kk.khatkit.uikit.mochi.LocalKkGlassButtons
import heizige.kk.khatkit.uikit.mochi.LocalKkNavBarStyle
import heizige.kk.khatkit.uikit.mochi.LocalKkNavigationBarMaterial
import heizige.kk.khatkit.uikit.mochi.LocalOptionSwitchExpressiveEnabled
import heizige.kk.khatkit.uikit.mochi.LocalOptionSwitchScale

private val ExtendLightColors = lightExtendColors()
private val ExtendDarkColors = darkExtendColors()

val LocalDarkMode = compositionLocalOf { false }

internal val DisplaySetting.resolvedMochiGlassStyle: MochiGlassStyle
    get() = mochiGlassStyle ?: if (glassBlurOnly) MochiGlassStyle.Frosted else MochiGlassStyle.Regular

internal fun mochiAppearanceMaterials(
    glassEnabled: Boolean,
    glassStyle: MochiGlassStyle,
    scrollEdge: MochiScrollEdge?,
): MochiMaterials {
    if (!glassEnabled) return MochiMaterials(scrollEdge = scrollEdge)
    val glass = MochiGlass(style = glassStyle)
    return mochiGlassMaterials(glass, scrollEdge = scrollEdge)
}

/**
 * 本仓 [ColorMode] → mochi 的配色模式：**只换明暗**，不换种子色/取色算法（预设主题运行期不注入）。
 *
 * 三态闭环：
 *  · [ColorMode.SYSTEM] → [ColorSchemeMode.System]：mochi 的 `ThemeController.currentColorScheme()`
 *    读 `isSystemInDarkTheme()`，系统切夜间即跟随（见 Theme.kt 里 `darkTheme` 的同一判定）；
 *  · [ColorMode.LIGHT] / [ColorMode.DARK] → `ColorSchemeMode.Light` / `.Dark`：强覆盖，与系统无关；
 *  · `darkTheme`（LocalDarkMode/扩展色/系统栏图标/代码高亮用）与配色同源于 `colorMode`，
 *    所以不会再出现「配色深、图标浅」的错位。单测见 `ColorModeMappingTest`。
 */
internal fun ColorMode.toMochiColorSchemeMode(): ColorSchemeMode = when (this) {
    ColorMode.SYSTEM -> ColorSchemeMode.System
    ColorMode.LIGHT -> ColorSchemeMode.Light
    ColorMode.DARK -> ColorSchemeMode.Dark
}

/**
 * 三态 → 明暗的**唯一**判定（配色、LocalDarkMode、扩展色、系统栏图标、代码高亮都读它）：
 * SYSTEM 跟随 [systemDark]，LIGHT/DARK 强覆盖系统。单测见 ColorModeMappingTest。
 */
internal fun ColorMode.resolveDark(systemDark: Boolean): Boolean = when (this) {
    ColorMode.SYSTEM -> systemDark
    ColorMode.LIGHT -> false
    ColorMode.DARK -> true
}

@Serializable
enum class ColorMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * 组合根主题（P2 起 theme 目录只讲 mochi 词汇）。
 *
 * 顺序：数据（调色板/字阶）→ [MochiTheme]（颜色/字阶/形状/系统栏图标对比度来源）→
 * 本仓自有 CompositionLocal（暗色标记、扩展色、卡片圆角、回弹、khromia 开关）→
 * material3 兼容层（见 `themecompat/CompatMaterial3.kt`，P6/P7 删除）。
 *
 * 系统栏图标对比度（原 `WindowCompat` 的 InsetsController 那段）已交给
 * [MochiTheme] 的 `systemBarAppearance`，本文件不再碰 Window/InsetsController。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhatKitTheme(
    colorMode: ColorMode = rememberCurrentColorMode(),
    hostNotices: Boolean = true,
    compactWindow: Boolean = false,
    syncStartupTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val settings by rememberUserSettingsState()
    val display = settings.displaySetting

    // 三态判定只此一处：配色、图标、扩展色都从这里拿同一个 boolean
    val darkTheme = colorMode.resolveDark(isSystemInDarkTheme())
    val profile = settings.activeLook
    val amoledDarkMode = profile.pureBlack
    androidx.compose.runtime.SideEffect {
        MochiGraphics.legacyFullLiquidGlass = display.mochiLegacyGlass && android.os.Build.VERSION.SDK_INT in 29..32
        MochiGraphics.forceGlsl = display.mochiForceGlsl && android.os.Build.VERSION.SDK_INT >= 33
    }

    val extendColors = if (darkTheme) ExtendDarkColors else ExtendLightColors

    // 调色板明暗必须由**本 app 的 ColorMode** 决定，不能交给 MochiTheme 的默认 controller：
    // 默认 controller 是 ColorSchemeMode.System，只看 isSystemInDarkTheme()，
    // 于是「设置里选浅色 + 系统是深色」会得到一套深色配色（而 LocalDarkMode/扩展色/系统栏图标
    // 都按浅色走），这就是浅/深色适配错位的根因。
    //
    // 种子色：关掉动态取色时用当前主题（预设 / 自定义）的种子色，开启时交给系统壁纸取色（Monet）。
    // 之前这里只传了明暗、没传 keyColor，于是换预设主题只改了设置里的 id、界面颜色不动 —— 选色形同虚设。
    val themeSeed: Color? = if (settings.dynamicColor) {
        null
    } else {
        PresetThemes.firstOrNull { it.id == settings.themeId }?.standardLight?.primary
            ?: settings.customThemes.firstOrNull { it.id == settings.themeId }
                ?.let { Color(it.primaryColorArgb.toInt()) }
    }
    val paletteStyle = display.mochiPaletteStyle
    val appearance = profile.palette
    val tonal = appearance == MochiAppearance.MOCHI && profile.tonal
    val mochiController = remember(colorMode, settings.dynamicColor, themeSeed, paletteStyle, tonal, amoledDarkMode) {
        ThemeController(
            colorSchemeMode = if (settings.dynamicColor) {
                when (colorMode) {
                    ColorMode.SYSTEM -> ColorSchemeMode.MonetSystem
                    ColorMode.LIGHT -> ColorSchemeMode.MonetLight
                    ColorMode.DARK -> ColorSchemeMode.MonetDark
                }
            } else {
                colorMode.toMochiColorSchemeMode()
            },
            keyColor = themeSeed ?: DefaultKeyColor,
            paletteStyle = paletteStyle,
            pureBlackDark = amoledDarkMode,
        ).apply { tonalSurfaces = tonal }
    }
    if (syncStartupTheme && !settings.init) {
        val splashPalette = if (appearance == MochiAppearance.MOCHI) {
            SystemSplashPalette(mochiController.colorScheme(false), mochiController.colorScheme(true))
        } else {
            null
        }
        SyncSystemSplashTheme(appearance, colorMode, paletteStyle, splashPalette)
    }
    val colors = when (appearance) {
        MochiAppearance.IOS -> iosColorScheme(darkTheme, pureBlackDark = amoledDarkMode)
        MochiAppearance.NOTHING -> nothingColorScheme(darkTheme, pureBlackDark = amoledDarkMode)
        MochiAppearance.MOCHI -> mochiController.currentColorScheme()
    }
    val controlPalette = remember(appearance, darkTheme) {
        when (appearance) {
            MochiAppearance.IOS -> iosControlPalette(darkTheme)
            MochiAppearance.NOTHING -> nothingControlPalette(darkTheme)
            MochiAppearance.MOCHI -> null
        }
    }
    val textStyles = remember(display.mochiSerifTitles) {
        val defaults = defaultTextStyles()
        if (display.mochiSerifTitles) defaults.withSerifDisplay() else defaults
    }

    val listCardStyle = remember(
        settings.listCardLargeCorner,
        settings.listCardSmallCorner,
        settings.listCardGap,
        profile.separate,
    ) {
        settings.resolveListStyle(profile.separate)
    }

    // 回弹（overscroll）：MD3 要**平台默认**（Android 12+ 拉伸回弹、以下 glow），
    // 只有 Miuix 才继续屏蔽。
    //
    // Miuix 侧的效果不由这里负责：`KedgeMiuixTheme` → `MiuixMaterialThemeBridge`
    // （Kedge/…/theme/MiuixMaterialBridge.kt:137）会在**更内层** provide
    // `MiuixOverscrollFactory`（内层覆盖外层），页面再用 `Modifier.overScrollVertical()`
    // （见 `core/ui/components/ui/miuix/MiuixSettingsPage.kt:152` 并配 `:158 overscrollEffect = null`）
    // 自己画 Miuix 风格的回弹。两条都不要抢，所以 Miuix 分支保持今天的 `null` 不变。
    //
    // 为什么不能再写死 `provides null`（foundation 1.12.0 源码逐条）：
    //  · `Overscroll.kt:343-347` `rememberOverscrollEffect()` 第一行就是
    //    `val overscrollFactory = LocalOverscrollFactory.current ?: return null`
    //    ⇒ 只要本层 provide null，**全 app 的滚动容器都拿不到 overscroll**（用户报的没回弹）。
    //  · `Overscroll.kt:390-393` `LocalOverscrollFactory` 的默认值是计算出来的
    //    `compositionLocalWithComputedDefaultOf { defaultOverscrollFactory() }`。
    //  · `AndroidOverscroll.android.kt:93-101` Android 实现：读 `LocalOverscrollConfiguration`，
    //    非空 ⇒ 返回 `AndroidEdgeEffectOverscrollFactory`（:100，:125-133 造
    //    `AndroidEdgeEffectOverscrollEffect`）。
    //  · `OverscrollConfiguration.android.kt:76-77` `LocalOverscrollConfiguration` 的默认值
    //    就是**非空**的 `OverscrollConfiguration()`（本仓没有任何地方 provide 它，已 grep 证实）。
    //  ⇒ 所以「把当前值原样转发下去」就等于本层不 provide，取的正是平台默认工厂。
    val overscrollFactory = LocalOverscrollFactory.current

    val effectsEnabled = profile.glass
    val reduceMotion = rememberKkReduceMotion()
    val glassButtons = effectsEnabled && profile.glassButtons
    val glassStyle = profile.glassStyle
    val mochiMaterials = remember(effectsEnabled, glassStyle, profile.topBar, profile.blur) {
        mochiAppearanceMaterials(
            glassEnabled = effectsEnabled,
            glassStyle = glassStyle,
            // 顶栏样式（实心 / 渐变模糊 / 毛玻璃 / 半透明）→ 材质里的滚动边缘参数；
            // 不传 null 才能让栏下渐进模糊生效
            scrollEdge = if (profile.blur) MochiScrollEdge.of(profile.topBar) else null,
        )
    }
    // Mochi falls back from control to bar when control is null. Bottom navigation
    // receives its material explicitly, so solid buttons can clear both roles.
    val componentMaterials = remember(mochiMaterials, glassButtons) {
        if (glassButtons) mochiMaterials else mochiMaterials.copy(bar = null, control = null)
    }
    val navBarStyle = remember(
        settings.displaySetting.navBarLabelStyle,
        settings.displaySetting.navBarCollapseOnScroll,
    ) {
        KkNavBarStyle(
            labelStyle = settings.displaySetting.navBarLabelStyle,
            collapseOnScroll = settings.displaySetting.navBarCollapseOnScroll,
        )
    }

    // 换主题的转场照 Mochi demo（MainActivity / DemoTheme）：揭开宿主包在主题外面，只拍画面；
    // 揭开 / 交叉淡化期间配色一步到位，洞里露出来的已经是最终颜色。嵌套的 KhatKitTheme 共用最外层那一个。
    val outerReveal = LocalKkThemeReveal.current
    val ownReveal = rememberMochiThemeRevealState()
    val reveal = outerReveal ?: ownReveal
    val themed: @Composable () -> Unit = {
    CompositionLocalProvider(
        LocalMochiIconProvider provides MochiLucide.Provider,
        LocalMochiControlPalette provides controlPalette,
        LocalMochiControlStyle provides if (profile.materialControls) M3ControlStyle else null,
        LocalMochiSegmentedLists provides profile.separate,
        LocalMochiTonalSurfaces provides tonal,
        LocalMochiHapticProfile provides display.mochiHapticProfile,
        LocalMochiSheetPresentation provides MochiSheetPresentation.Adaptive,
    ) {
    MochiTheme(
        colors = animateMochiColorScheme(colors, animate = !reveal.isRevealing),
        textStyles = textStyles,
        systemBarAppearance = !darkTheme,
        materials = componentMaterials,
    ) {
        CompositionLocalProvider(
            LocalDarkMode provides darkTheme,
            // FX1 总开关：Kk 层按压形变 / 触觉 / 高光都读它（见 uikit/mochi/LocalKkEffects.kt）
            LocalKkEffectsEnabled provides effectsEnabled,
            LocalKkReduceMotion provides reduceMotion,
            LocalMochiReduceMotion provides reduceMotion,
            // 设置里「按钮样式」：栏按钮（返回键 / 顶栏图标按钮）玻璃 or 实心，读它
            LocalKkGlassButtons provides glassButtons,
            LocalKkNavigationBarMaterial provides mochiMaterials.bar,
            LocalMochiPredictiveBack provides display.mochiPredictiveBack,
            // 设置里「导航栏样式」：底部导航栏标签样式 / 滚动收起
            LocalKkNavBarStyle provides navBarStyle,
            LocalExtendColors provides extendColors,
            // U8：Miuix 已删，回弹一律走 Mochi 的工厂（根 ProvideMochiOverscroll 提供），不再有置空分支。
            LocalOverscrollFactory provides overscrollFactory,
            LocalListCardStyle provides listCardStyle,
            LocalOptionSwitchScale provides 1f,
            LocalOptionSwitchExpressiveEnabled provides false,
        ) {
            ProvideMaterial3Theme(amoled = amoledDarkMode) {
                // MaterialTheme 会设置默认水波；在桥接层内统一接管 Foundation 的按压、悬停和焦点反馈。
                CompositionLocalProvider(
                    LocalIndication provides mochiPressIndication(),
                ) {
                    // U4f1：全局 Toast 宿主（Mochi 胶囊）。Toast.show() 的跨页面提示都落在这里，
                    // 新的提示替换旧的，不堆叠；host 只吃胶囊区域的触摸。
                    androidx.compose.foundation.layout.Box(modifier = if (compactWindow) androidx.compose.ui.Modifier else androidx.compose.ui.Modifier.fillMaxSize()) {
                        content()
                        if (outerReveal == null && hostNotices) heizige.kk.khatkit.uikit.mochi.KkToastHost()
                    }
                }
            }
        }
    }
    }
    }
    val size = LocalWindowInfo.current.containerSize
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val width = display.mochiWidthDp?.takeIf { it in MochiWidthRange && size.width > 0 && size.height > 0 }
    val scale = if (width == null) density.density else minOf(size.width, size.height).toFloat() / width
    val viewport = remember(config, size, width, scale) {
        if (width == null) config else Configuration(config).apply {
            screenWidthDp = (size.width / scale).roundToInt()
            screenHeightDp = (size.height / scale).roundToInt()
            smallestScreenWidthDp = width
            densityDpi = (scale * 160f).roundToInt()
        }
    }
    CompositionLocalProvider(
        LocalKkThemeReveal provides reveal,
        LocalAppLayout provides display.mochiLayout,
        LocalAppNavigation provides display.mochiNavigation,
        LocalDensity provides remember(density, scale) {
            if (scale == density.density) density else Density(scale, density.fontScale)
        },
        LocalConfiguration provides viewport,
    ) {
        if (outerReveal == null && !compactWindow) {
            MochiThemeRevealHost(reveal, androidx.compose.ui.Modifier.fillMaxSize(), themed)
        } else {
            themed()
        }
    }
}

/**
 * 换主题的转场（Mochi 的 [MochiThemeRevealState]），由最外层 [KhatKitTheme] 提供。
 * 换明暗用 `revealIfShadeChanges`（从手指处揭开），换整套外观（效果开关等）用 `crossfadeOrChange`。
 */
val LocalKkThemeReveal = staticCompositionLocalOf<MochiThemeRevealState?> { null }

/**
 * 切颜色模式的统一入口（照 Mochi demo）：深浅真的变了才从手指处揭开，没变（系统浅色时在「浅色」「跟随系统」间切）就直接改。
 */
@Composable
fun rememberColorModeChanger(state: androidx.compose.runtime.MutableState<ColorMode>): (ColorMode) -> Unit {
    val reveal = LocalKkThemeReveal.current
    val systemDark = isSystemInDarkTheme()
    return { mode ->
        reveal.revealIfShadeChanges(state.value.resolveDark(systemDark), mode.resolveDark(systemDark)) { state.value = mode }
    }
}
