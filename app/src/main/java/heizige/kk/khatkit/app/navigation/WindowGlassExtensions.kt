package heizige.kk.khatkit.app.navigation

import heizige.kk.khatkit.app.Screen

/**
 * Mochi 导航主机的整窗录制（`MochiNavHost(windowGlass = ...)`）开关。
 *
 * 侧推转场期间必须关掉：Mochi 0.4.0-khatkit.14 在新页推入时会把整窗录进离屏图层，
 * 新页已经组合、语义树也在，但窗口可能一直停在上一帧（整页空白，轻点后才出现）。
 * Mochi 自己的 demo（`DemoApp.kt`）用同一规避方式：push 期间 `windowGlass = false`，
 * `isTransitioning` 结束后再恢复录制。转场里的玻璃按钮仍会取样自己所在页，不会变纯色；
 * 关掉后只有菜单/面板的窗口取样退回到页面来源。
 *
 * WebView 始终不录：把 WebView 画进玻璃的离屏图层会让 Vulkan 设备的渲染线程崩溃。
 */
internal fun mochiWindowGlassEnabled(screen: Screen?, transitioning: Boolean): Boolean =
    !transitioning && screen !is Screen.WebView
