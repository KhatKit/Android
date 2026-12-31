package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ui.KkFilterChip
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import kotlin.uuid.Uuid

/**
 * 底部水平滚动模型选择 Chip 行。
 *
 * 仅在启用的服务商下存在 ≥2 个聊天模型时显示。当前角色的模型为选中态；
 * 点击其他 Chip 触发 [onSelectModel] 切换。
 *
 * 置于 ChatInput 上方，让用户在发送前快速切模型。
 */
@Composable
internal fun ChatModelChipRow(
    settings: Settings,
    assistant: Assistant,
    onSelectModel: (Uuid) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 只取启用服务商下的 CHAT 模型
    val models = remember(settings.providers) {
        settings.providers
            .filter { it.enabled }
            .flatMap { it.models }
            .filter { it.type == ModelType.CHAT }
    }
    // 少于 2 个模型时不渲染（无从选择）
    if (models.size < 2) return

    val currentModelId = assistant.chatModelId ?: settings.chatModelId
    val listState = rememberLazyListState()

    LazyRow(
        state = listState,
        modifier = modifier.mochiScrollFadeMask(listState, vertical = false),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        items(models, key = { it.id }) { model ->
            KkFilterChip(
                selected = model.id == currentModelId,
                onClick = { if (model.id != currentModelId) onSelectModel(model.id) },
                label = model.displayName,
                showCheck = false,
            )
        }
    }
}
