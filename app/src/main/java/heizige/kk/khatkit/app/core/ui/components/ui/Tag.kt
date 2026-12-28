package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.MochiStatusLevel
import heizige.kk.khatkit.uikit.mochi.MochiStatusTag
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiTheme

enum class TagType(val level: MochiStatusLevel) {
    DEFAULT(MochiStatusLevel.Neutral),
    INFO(MochiStatusLevel.Info),
    WARNING(MochiStatusLevel.Warning),
}

@Composable
fun Tag(text: String, type: TagType = TagType.DEFAULT) {
    MochiStatusTag(text, level = type.level)
}

/** 与文字标签同一字阶和内边距，供输入 → 输出等多图标组合使用。 */
@Composable
fun Tag(icons: @Composable RowScope.() -> Unit) {
    val colors = MochiTheme.colorScheme
    CompositionLocalProvider(
        LocalContentColor provides colors.onSurfaceVariant,
        LocalTextStyle provides MochiTheme.textStyles.footnote,
    ) {
        Row(
            Modifier.background(colors.surfaceContainerHighest, MochiCapsule)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = icons,
        )
    }
}
