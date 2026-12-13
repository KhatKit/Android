package heizige.kk.khatkit.uikit.mochi

import androidx.compose.ui.Modifier
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/**
 * U4f1：替代 Khromia `Toast`。**调用点 API 保持 `Toast.show(...)` 不变**，只换 import。
 *
 * 全局单例状态：[queue] 是唯一队列入口，后到的提示替换当前条（不堆叠）；
 * 由根部的 [KkToastHost] 订阅并转给 Mochi 的 MochiToastHost 渲染。
 */
data class ToastModel(
    val message: String,
    val isError: Boolean = false,
    val iconVector: ImageVector? = null,
    val iconPainter: Painter? = null,
    val durationMillis: Long = Toast.SHORT_DURATION,
    /** 每条提示的序号：同文案连着来两次也要能再放一次（host 的 LaunchedEffect 按它取 key）。 */
    val id: Long = 0L,
    val subtitle: String? = null,
    internal val action: ToastAction? = null,
)

/** 一次操作只完成一次；被替换、取消或超时的提示不能再触发旧操作。 */
class ToastAction internal constructor() {
    internal val result = CompletableDeferred<Boolean>()
}

/**
 * [Toast.showProgress] 返回的句柄：操作结束时调用 [dismiss] 收起那条「进行中」提示。
 * 只有队里当前那条还是它时才收（后来居上的结果提示不会被误收）。
 */
class ToastHandle internal constructor(private val id: Long) {
    fun dismiss() = Toast.dismiss(id)
}

object Toast {
    const val SHORT_DURATION: Long = 2200L

    /** 「进行中」提示的时长：不自动消失，只能靠 [ToastHandle.dismiss] 收起。 */
    const val INFINITE_DURATION: Long = Long.MAX_VALUE

    internal val queue = MutableStateFlow<ToastModel?>(null)
    private val seq = AtomicLong()

    private fun nextId(): Long = seq.incrementAndGet()

    private fun publish(model: ToastModel) {
        val old = queue.value
        queue.value = model
        old?.action?.result?.complete(false)
    }

    fun show(message: String, isError: Boolean = false) {
        publish(ToastModel(message = message, isError = isError, id = nextId()))
    }

    fun show(message: String, icon: ImageVector, isError: Boolean = false) {
        publish(ToastModel(message = message, isError = isError, iconVector = icon, id = nextId()))
    }

    fun show(message: String, painter: Painter, isError: Boolean = false) {
        publish(ToastModel(message = message, isError = isError, iconPainter = painter, id = nextId()))
    }

    /** 整条 Mochi 胶囊可点，副标题显示动作；挂起至点击、替换、超时或调用方取消。 */
    suspend fun showAction(
        message: String,
        actionLabel: String,
        durationMillis: Long = 5000L,
    ): Boolean {
        val action = ToastAction()
        val id = nextId()
        publish(
            ToastModel(
                message = message,
                subtitle = actionLabel,
                durationMillis = durationMillis,
                action = action,
                id = id,
            ),
        )
        return try {
            withTimeoutOrNull(durationMillis) { action.result.await() } ?: false
        } finally {
            dismiss(id)
        }
    }

    /**
     * 显示一条「进行中」提示（如「保存中…」）：**不会自动消失**，操作结束后调
     * [ToastHandle.dismiss] 收起，再 [show] 结果提示 —— 两者不会叠在一起。
     *
     * 对应上游 96a9bed4d 的 ToasterState.showProgress。
     */
    fun showProgress(message: String, icon: ImageVector? = null): ToastHandle {
        val id = nextId()
        publish(ToastModel(
            message = message,
            iconVector = icon,
            durationMillis = INFINITE_DURATION,
            id = id,
        ))
        return ToastHandle(id)
    }

    /** 调用方自带 Composable 内容：收起后只剩 message（Mochi 胶囊不支持自定义槽）。 */
    fun showCustom(
        alwaysShow: Boolean = false,
        duration: Long = SHORT_DURATION,
        content: @Composable () -> Unit,
    ) {
        publish(ToastModel(message = "", durationMillis = duration, id = nextId()))
    }

    fun dismiss() {
        val old = queue.value
        queue.value = null
        old?.action?.result?.complete(false)
    }

    /** 按 id 收：只有当前那条还是它时才清队列（结果提示已经顶上来时不要被后到的句柄收掉）。 */
    internal fun dismiss(id: Long) {
        val current = queue.value ?: return
        if (current.id == id && queue.compareAndSet(current, null)) {
            current.action?.result?.complete(false)
        }
    }

    internal fun performAction(id: Long) {
        val current = queue.value ?: return
        if (current.id == id) current.action?.result?.complete(true)
    }

    /** 根 host 用：把最新一条转成 Mochi 的 show 调用。 */
    @Composable
    internal fun collectForHost(): ToastModel? {
        val model by queue.collectAsState()
        return model
    }
}

/** 订阅 [Toast.queue] 并用 Mochi 胶囊渲染。 */
@Composable
fun KkToastHost(modifier: Modifier = Modifier) {
    val state = rememberMochiToastState()
    val model = Toast.collectForHost()
    // 操作提示等待调用者处理结果；取消/超时后也要让库宿主收起。
    var persistentShown by remember { mutableStateOf(false) }
    // key 用 id 而不是整条 model：同文案连来两次也能再放一次（原实现靠 show 完立刻 dismiss 达到同样效果）。
    LaunchedEffect(model?.id) {
        val m = model
        if (m == null) {
            if (persistentShown) {
                persistentShown = false
                state.dismiss()
            }
            return@LaunchedEffect
        }
        persistentShown = m.durationMillis == Toast.INFINITE_DURATION || m.action != null
        val icon: (@Composable (Color) -> Unit)? = when {
            m.iconVector != null -> { tint -> Icon(m.iconVector, contentDescription = null, tint = tint) }
            m.iconPainter != null -> { tint -> Icon(m.iconPainter, contentDescription = null, tint = tint) }
            m.isError -> { _ -> MochiIonicon("alert-circle", tint = MochiTheme.colorScheme.error) }
            m.durationMillis == Toast.INFINITE_DURATION -> { tint -> MochiIonicon("time", tint = tint) }
            else -> { tint -> MochiIonicon("information-circle", tint = tint) }
        }
        state.show(
            title = m.message,
            subtitle = m.subtitle,
            icon = icon,
            durationMillis = m.durationMillis,
            onClick = if (m.action != null) ({ Toast.performAction(m.id) }) else null,
        )
        // 定时提示立刻从队列消费掉，让位给下一条；进行中的提示留在队里，等句柄收起
        if (!persistentShown) Toast.dismiss(m.id)
    }
    // 默认配色会随玻璃底色切换文字对比度。
    MochiToastHost(state = state, modifier = modifier)
}
