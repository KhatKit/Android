package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 追加闭合的水波圆：两组正弦改变相对半径，二次贝塞尔过相邻点的中点。
 * 调用方缓存 Path 并在每次绘制前 rewind；逐点计算避免每帧分配采样数组。
 */
internal fun Path.appendBlob(center: Offset, radius: Float, amplitude: Float, phase: Float) {
    val count = 72
    fun point(i: Int): Offset {
        val theta = 2f * PI.toFloat() * i / count
        val wave = 0.6f * sin(3f * theta + phase) + 0.4f * sin(5f * theta - 1.7f * phase)
        val rr = radius * (1f + amplitude * wave)
        return Offset(center.x + rr * cos(theta), center.y + rr * sin(theta))
    }
    fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)

    val first = point(0)
    val start = mid(point(count - 1), first)
    moveTo(start.x, start.y)
    var control = first
    for (i in 0 until count) {
        val next = if (i == count - 1) first else point(i + 1)
        val end = mid(control, next)
        quadraticTo(control.x, control.y, end.x, end.y)
        control = next
    }
    close()
}
