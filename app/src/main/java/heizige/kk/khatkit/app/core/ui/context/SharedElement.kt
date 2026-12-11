package heizige.kk.khatkit.app.core.ui.context

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf

/**
 * 可空：`null` 表示「这一段不要参与共享元素转场」。
 *
 * 之前是非空 + `error(...)`，于是任何子 composition 都只能被动继承 Activity 那个
 * scope，没法局部关掉。现在允许置空，配合 [NoHeroTransition] 使用。
 */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/**
 * 让一段内容不参与 shared element 转场。
 *
 * 搜索结果与独立窗口中的条目只做普通导航，不让头像等内容与底层页面重复配对。
 * MochiSearchOverlay 自己拥有浮层进退场，结果条目无需再叠加 hero 转场。
 */
@Composable
fun NoHeroTransition(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSharedTransitionScope provides null) {
        content()
    }
}
