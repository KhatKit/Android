package heizige.kk.khatkit.app.core.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.annotation.StyleRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.MochiAppearance
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.PaletteStyle

/**
 * 系统在应用进程启动前绘制启动页，只改 Compose 主题无法影响它。
 * Android 12+ 会按资源名称持久化此主题，下一次冷启动即可直接使用所选外观和明暗模式。
 * 这里只由主 Activity 的主题根调用，预览和其它主题宿主不改系统记录。
 */
@Composable
internal fun SyncSystemSplashTheme(
    appearance: MochiAppearance,
    colorMode: ColorMode,
    paletteStyle: PaletteStyle,
    palette: SystemSplashPalette?,
) {
    val activity = LocalActivity.current
    val theme = remember(appearance, colorMode, paletteStyle, palette) {
        systemSplashTheme(appearance, colorMode, paletteStyle, palette)
    }
    LaunchedEffect(activity, theme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activity?.splashScreen?.setSplashScreenTheme(theme)
        }
    }
}

internal data class SystemSplashThemes(
    @param:StyleRes val system: Int,
    @param:StyleRes val light: Int,
    @param:StyleRes val dark: Int,
) {
    @StyleRes
    fun forMode(mode: ColorMode): Int = when (mode) {
        ColorMode.SYSTEM -> system
        ColorMode.LIGHT -> light
        ColorMode.DARK -> dark
    }
}

/** 同时匹配两套明暗，跟随系统的启动主题不会冻结上次退出时的明暗。 */
internal data class SystemSplashPalette(
    val lightBackground: Int,
    val lightForeground: Int,
    val darkBackground: Int,
    val darkForeground: Int,
) {
    constructor(light: MochiColorScheme, dark: MochiColorScheme) : this(
        light.background.toArgb(), light.primary.toArgb(),
        dark.background.toArgb(), dark.primary.toArgb(),
    )

    fun distanceTo(other: SystemSplashPalette): Long =
        colorDistance(lightBackground, other.lightBackground) +
            colorDistance(lightForeground, other.lightForeground) +
            colorDistance(darkBackground, other.darkBackground) +
            colorDistance(darkForeground, other.darkForeground)
}

internal data class ExportedSplashPalette(
    val style: PaletteStyle,
    val colors: SystemSplashPalette,
    val themes: SystemSplashThemes,
)

private fun colorDistance(first: Int, second: Int): Long = (0..16 step 8).sumOf { shift ->
    val delta = ((first ushr shift) and 0xff) - ((second ushr shift) and 0xff)
    delta.toLong() * delta
}

// 资源名称须跨版本稳定：系统保存名称而非 ID；System 资源跟随 -night，不冻结退出时的明暗。
@StyleRes
internal fun systemSplashTheme(
    appearance: MochiAppearance,
    colorMode: ColorMode,
    paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    palette: SystemSplashPalette? = null,
): Int {
    if (appearance == MochiAppearance.MOCHI && palette != null) {
        // 平台只持久化已打包的主题名。预设和算法精确匹配；任意自定义色 / 壁纸色取同算法中最接近的色板。
        exportedMochiSplashPalettes.asSequence()
            .filter { it.style == paletteStyle }
            .minByOrNull { it.colors.distanceTo(palette) }
            ?.let { return it.themes.forMode(colorMode) }
    }
    return when (appearance) {
        MochiAppearance.MOCHI -> when (colorMode) {
            ColorMode.SYSTEM -> R.style.Theme_KhatKit_Splash_Mochi
            ColorMode.LIGHT -> R.style.Theme_KhatKit_Splash_Mochi_Light
            ColorMode.DARK -> R.style.Theme_KhatKit_Splash_Mochi_Dark
        }
        MochiAppearance.IOS -> when (colorMode) {
            ColorMode.SYSTEM -> R.style.Theme_KhatKit_Splash_Ios
            ColorMode.LIGHT -> R.style.Theme_KhatKit_Splash_Ios_Light
            ColorMode.DARK -> R.style.Theme_KhatKit_Splash_Ios_Dark
        }
        MochiAppearance.NOTHING -> when (colorMode) {
            ColorMode.SYSTEM -> R.style.Theme_KhatKit_Splash_Nothing
            ColorMode.LIGHT -> R.style.Theme_KhatKit_Splash_Nothing_Light
            ColorMode.DARK -> R.style.Theme_KhatKit_Splash_Nothing_Dark
        }
    }
}
