package heizige.kk.khatkit.app.core.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.annotation.StyleRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.MochiAppearance

/**
 * 系统在应用进程启动前绘制启动页，只改 Compose 主题无法影响它。
 * Android 12+ 会按资源名称持久化此主题，下一次冷启动即可直接使用所选外观和明暗模式。
 * 这里只由主 Activity 的主题根调用，预览和其它主题宿主不改系统记录。
 */
@Composable
internal fun SyncSystemSplashTheme(appearance: MochiAppearance, colorMode: ColorMode) {
    val activity = LocalActivity.current
    val theme = systemSplashTheme(appearance, colorMode)
    LaunchedEffect(activity, theme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activity?.splashScreen?.setSplashScreenTheme(theme)
        }
    }
}

// 资源名称须跨版本稳定：系统保存名称而非 ID；System 资源跟随 -night，不冻结退出时的明暗。
@StyleRes
internal fun systemSplashTheme(appearance: MochiAppearance, colorMode: ColorMode): Int =
    when (appearance) {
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
