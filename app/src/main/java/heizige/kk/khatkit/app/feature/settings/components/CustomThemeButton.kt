package heizige.kk.khatkit.app.feature.settings.components

import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import heizige.kk.khatkit.app.core.ui.theme.CustomTheme
import heizige.kk.khatkit.app.core.ui.theme.LocalDarkMode
import heizige.kk.khatkit.app.core.ui.icons.utility.check

@Composable
fun CustomThemeButtonGroup(
    themes: List<CustomTheme>,
    selectedThemeId: String,
    modifier: Modifier = Modifier,
    onChangeTheme: (String) -> Unit,
) {
    val horizontalState = rememberScrollState()
    Column(
        modifier = modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .mochiScrollFadeMask(horizontalState, vertical = false)
                .horizontalScroll(horizontalState, flingBehavior = MochiScrollDefaults.flingBehavior()),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            themes.fastForEach { theme ->
                CustomThemeButton(
                    theme = theme,
                    selected = theme.id == selectedThemeId,
                    onClick = { onChangeTheme(theme.id) },
                )
            }
        }
    }
}

@Composable
private fun CustomThemeButton(
    theme: CustomTheme,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val darkMode = LocalDarkMode.current
    val scheme = theme.generateColorScheme(darkMode)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(MochiTheme.shapes.large)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(8.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(
                modifier = Modifier
                    .clip(CircleShape)
                    .size(48.dp)
            ) {
                drawRect(color = scheme.primaryContainer, size = size)
                drawRect(
                    color = scheme.secondaryContainer,
                    size = size,
                    topLeft = Offset(x = size.width / 2, y = 0f),
                )
                drawRect(
                    color = scheme.tertiaryContainer,
                    size = size,
                    topLeft = Offset(x = size.width / 2, y = size.height / 2),
                )
                drawCircle(
                    color = scheme.primary,
                    radius = if (selected) 12.dp.toPx() else 8.dp.toPx(),
                    center = Offset(x = size.width / 2, y = size.height / 2)
                )
            }
            if (selected) {
                Icon(
                    check,
                    contentDescription = null,
                    tint = scheme.onPrimary
                )
            }
        }
        Text(
            text = theme.name.ifEmpty { "?" },
            style = MaterialTheme.typography.bodyMedium.copy(color = scheme.primary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
