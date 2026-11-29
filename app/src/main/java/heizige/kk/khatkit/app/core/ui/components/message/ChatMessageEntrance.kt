package heizige.kk.khatkit.app.core.ui.components.message

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkMotionSpecs
import heizige.kk.khatkit.uikit.mochi.LocalKkEffectsEnabled
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import ui.feice.mochi.anim.MochiSprings
import kotlin.uuid.Uuid

/** 只在新发出的用户气泡上播一次，懒列表回收、重新进会话与历史消息均不重播。 */
@Composable
internal fun outgoingMessageEntrance(messageId: Uuid, animate: Boolean): Modifier {
    val effectsEnabled = LocalKkEffectsEnabled.current && !rememberKkReduceMotion()
    var entered by rememberSaveable(messageId.toString()) { mutableStateOf(!animate) }
    val progress = remember(messageId) { Animatable(if (entered || !effectsEnabled) 1f else 0f) }
    val settled by remember(progress) {
        derivedStateOf { progress.value == 1f && !progress.isRunning }
    }
    LaunchedEffect(messageId, effectsEnabled) {
        if (!effectsEnabled) {
            entered = true
            progress.snapTo(1f)
        } else if (!entered) {
            entered = true
            // 气泡先完成排版，再从靠近输入栏的右下角浮出。
            repeat(2) { withFrameNanos { } }
            progress.animateTo(1f, MochiSprings.snappy(KkMotionSpecs.MessageEnterDurationMs))
        }
    }
    if (!effectsEnabled || settled) return Modifier
    return Modifier.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = 28.dp.toPx() * (1f - p)
        scaleX = 0.92f + 0.08f * p
        scaleY = scaleX
        transformOrigin = TransformOrigin(1f, 1f)
    }
}
