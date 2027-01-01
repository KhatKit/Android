package heizige.kk.khatkit.uikit.mochi

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.basic.MochiSurface
import ui.feice.mochi.basic.MochiDividerDefaults
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.effect.content.mochiAnimateHeight

/** 在读取处解析颜色，嵌套的原生 Mochi 按钮可以覆盖外层页面、卡片的前景。 */
@Composable
fun ProvideMochiContentColor(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor providesComputed { ui.feice.mochi.theme.LocalContentColor.currentValue },
        content = content,
    )
}

/** Mochi 负责形状、前景和交互；旧插槽里的 Material Text / Icon 同步前景色。 */
@Composable
fun KkSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    color: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    shape: Shape? = null,
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    val outline = shape ?: MochiTheme.shapes.medium
    val foreground = if (contentColor == Color.Unspecified) MochiTheme.colorScheme.onSurface else contentColor
    MochiSurface(
        modifier = if (border == null) modifier else modifier.border(border, outline),
        shape = outline,
        color = if (color == Color.Unspecified) MochiTheme.colorScheme.surface else color,
        contentColor = foreground,
        enabled = enabled,
        onClick = onClick,
    ) {
        ProvideMochiContentColor(content)
    }
}

@Composable
fun KkCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(MochiListDefaults.RowPadding),
    color: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    shape: Shape? = null,
    onClick: (() -> Unit)? = null,
    colors: androidx.compose.material3.CardColors? = null,
    border: BorderStroke? = null,
    animateHeight: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val outline = shape ?: MochiTheme.shapes.extraLarge
    val ownsHeight = animateHeight && !LocalKkContentSizeOwner.current
    KkSurface(
        modifier = modifier.mochiAnimateHeight(shape = outline, enabled = ownsHeight && !rememberKkReduceMotion()),
        onClick = onClick,
        shape = outline,
        color = if (color != Color.Unspecified) color else colors?.containerColor ?: MochiDefaults.groupedContainer(),
        contentColor = if (contentColor != Color.Unspecified) contentColor else colors?.contentColor ?: MochiTheme.colorScheme.onSurface,
        border = border,
    ) {
        CompositionLocalProvider(
            LocalKkContentSizeOwner provides (ownsHeight || LocalKkContentSizeOwner.current),
        ) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** 状态提示卡（警告/错误/信息）。配色取 Mochi 的 error / secondary 容器色。 */
@Composable
fun MochiWarningCard(
    message: String,
    modifier: Modifier = Modifier,
    /** 旧 MochiStatusLevel：只用于选色，传 null 走 warning 默认（error 容器色）。 */
    level: Any? = null,
    onClick: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val scheme = MochiTheme.colorScheme
    KkSurface(
        modifier = modifier,
        onClick = onClick,
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
        shape = MochiTheme.shapes.large,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            androidx.compose.material3.Text(message)
            action?.invoke()
        }
    }
}

@Composable
fun MochiHorizontalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp? = null,
    color: Color? = null,
) {
    ui.feice.mochi.basic.MochiHorizontalDivider(
        modifier = modifier,
        thickness = thickness ?: MochiDividerDefaults.Thickness,
        color = color ?: MochiDividerDefaults.color(),
    )
}

@Composable
fun MochiVerticalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp? = null,
    color: Color? = null,
) {
    ui.feice.mochi.basic.MochiVerticalDivider(
        modifier = modifier,
        thickness = thickness ?: MochiDividerDefaults.Thickness,
        color = color ?: MochiDividerDefaults.color(),
    )
}
