package heizige.kk.khatkit.app.core.ui.components.ui

import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.theme.LocalDarkMode
import heizige.kk.khatkit.app.core.util.computeAIIconByName
import ui.feice.mochi.basic.MochiAvatar
import ui.feice.mochi.basic.MochiAvatarDefaults
import ui.feice.mochi.basic.MochiFramedAvatar

@Composable
private fun AIIcon(
    path: String?,
    name: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    /**
     * 底色。缺省 [Color.Unspecified] = 主题 `secondaryContainer`（中性底，不再按提供商
     * 分品牌色）；调用点显式传色时以调用点为准，行为与改动前一致。
     */
    color: Color = Color.Unspecified,
) {
    val background = color.takeOrElse { MaterialTheme.colorScheme.secondaryContainer }
    // 图形色（单色）：缺省主题的 onSecondaryContainer（底色上的内容色）；显式传色时沿用环境
    // 内容色 —— 与改动前「CSS fill 取 LocalContentColor」的行为一致。
    val contentColor = if (color == Color.Unspecified) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        LocalContentColor.current
    }
    val context = LocalContext.current
    val model = remember(path, context) {
        path?.let {
            ImageRequest.Builder(context)
                .data("file:///android_asset/icons/$it")
                .build()
        }
    }
    BoxWithConstraints(
        modifier = modifier.size(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val diameter = minOf(maxWidth, maxHeight)
        // Brand images and initials share the same frame, background and circular clip.
        MochiFramedAvatar(size = diameter, frameColor = background) {
            if (model == null) {
                MochiAvatar(
                    initials = name.trim().take(1).uppercase().ifBlank { "?" },
                    modifier = Modifier.fillMaxSize().semantics { contentDescription = name },
                    size = diameter - MochiAvatarDefaults.FrameInset * 2,
                    background = SolidColor(background),
                    contentColor = contentColor,
                )
            } else {
                AsyncImage(
                    model = model,
                    contentDescription = name,
                    colorFilter = ColorFilter.tint(contentColor),
                    modifier = Modifier
                        .fillMaxSize()
                        .background(background)
                        .padding(3.dp),
                )
            }
        }
        if (loading) {
            KkActivityIndicator(Modifier.align(Alignment.BottomEnd), size = 12.dp)
        }
    }
}

@Composable
fun AutoAIIcon(
    name: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    /**
     * 底色，语义同 [AIIcon]：缺省主题 `secondaryContainer`；匹配不到图标时在同一个圆形框内显示首字。
     */
    color: Color = Color.Unspecified,
) {
    val path = remember(name) { computeAIIconByName(name) }
    AIIcon(
        path = path,
        name = name,
        modifier = modifier,
        loading = loading,
        color = color,
    )
}

@Preview
@Composable
private fun PreviewAutoAIIcon() {
    Column {
        AutoAIIcon("测试")
    }
}

@Composable
fun SiliconFlowPowerByIcon(modifier: Modifier = Modifier) {
    val darkMode = LocalDarkMode.current
    if (!darkMode) {
        AsyncImage(model = R.drawable.siliconflow_light, contentDescription = null, modifier = modifier)
    } else {
        AsyncImage(model = R.drawable.siliconflow_dark, contentDescription = null, modifier = modifier)
    }
}
