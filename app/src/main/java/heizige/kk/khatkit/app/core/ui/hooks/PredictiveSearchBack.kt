package heizige.kk.khatkit.app.core.ui.hooks

import heizige.kk.khatkit.app.LocalPageRoute
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.anim.MochiMotionTokens
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import heizige.kk.khatkit.app.PageBackInterceptor

/**
 * 顶栏搜索展开状态，暴露一个 0f（标题态）→ 1f（搜索态）的跟手进度。
 *
 * - 点击搜索/返回按钮切换 [expanded] 时，进度按 [animationSpec] 补间；
 * - 展开状态下系统返回手势（预测性返回）实时把返回进度映射为收起进度：
 *   手势进度 0→1 对应收起进度 0→1，标题/搜索框/箭头全部跟手；
 * - 手势提交（松手返回）时调用 [onCollapse]，由调用方把展开布尔置为 false；
 * - 手势取消时进度弹回展开态。
 *
 * 返回事件由页面宿主统一分发，搜索只在展开时登记自己的关闭与预览动作。
 */
@Composable
fun rememberSearchExpandState(
    expanded: Boolean,
    onCollapse: () -> Unit,
    animationSpec: FiniteAnimationSpec<Float> = MochiMotionTokens.Settle,
): SearchExpandState {
    val progress = remember { Animatable(if (expanded) 1f else 0f) }
    // 手势是否正在进行。调用方据此判断该跟手 [progress] 还是用自己补间，
    // 否则手势进度归零的一帧会误判为「没在拖动」而闪回。
    val dragging = remember { mutableStateOf(false) }
    val settleGeneration = remember { mutableIntStateOf(0) }
    val currentOnCollapse by rememberUpdatedState(onCollapse)

    val reduced = rememberKkReduceMotion()
    LaunchedEffect(expanded, dragging.value, settleGeneration.intValue, reduced, animationSpec) {
        if (!dragging.value) {
            val target = if (expanded) 1f else 0f
            if (reduced) progress.snapTo(target) else progress.animateTo(target, animationSpec)
        }
    }

    val expandBackTokenRoute = LocalPageRoute.current
    val expandBackToken = remember { Any() }
    DisposableEffect(expanded, expandBackTokenRoute) {
        if (expanded) {
            // 以业务展开状态保持登记，拖到进度 1 时也不能中途撤销返回处理器。
            PageBackInterceptor.pushPredictive(
                token = expandBackToken,
                ownerRoute = expandBackTokenRoute,
                handler = {
                    currentOnCollapse()
                    true
                },
                predictiveHandler = { backEvents ->
                    val startProgress = progress.value
                    dragging.value = true
                    try {
                        backEvents.collect { event ->
                            progress.snapTo(startProgress * (1f - event.progress.coerceIn(0f, 1f)))
                        }
                        currentOnCollapse()
                    } finally {
                        // commit 后续播到收起态；cancel 保持 expanded，由同一动画恢复展开态。
                        // 不吞 CancellationException，也不在已取消的手势协程里启动恢复动画。
                        dragging.value = false
                        // 极短手势可能在同一帧开始/取消，仍需重新启动被 snapTo 中断的补间。
                        settleGeneration.intValue++
                    }
                },
            )
        }
        onDispose { PageBackInterceptor.pop(expandBackToken) }
    }

    return remember(progress) { SearchExpandState(progress.asState(), dragging) }
}

/**
 * [rememberSearchExpandState] 返回的进度容器。
 *
 * @param progress 0f（标题态）→ 1f（搜索态）的展开进度。
 * @param dragging 预测性返回手势是否正在进行；为 true 时应直接使用 [progress]，
 *   否则手势收尾那一帧容易与自身补间打架，表现为「收起动画播两遍」。
 */
@Stable
class SearchExpandState internal constructor(
    val progress: State<Float>,
    val dragging: State<Boolean>,
)
