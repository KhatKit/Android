package heizige.kk.khatkit.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import ui.feice.mochi.basic.MochiSelectFrame
import ui.feice.mochi.basic.MochiSelectionCheck
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.effect.glass.mochiBackdropSource
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun MochiGlassStylePreview(selected: MochiGlassStyle, onSelect: (MochiGlassStyle) -> Unit) {
    val options = listOf(
        MochiGlassStyle.Regular to stringResource(R.string.setting_theme_glass_regular),
        MochiGlassStyle.Frosted to stringResource(R.string.setting_theme_glass_frosted),
        MochiGlassStyle.Thick to stringResource(R.string.setting_theme_glass_thick),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.setting_mochi_glass_preview),
            style = MochiTheme.textStyles.footnote,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            options.forEach { (style, label) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MochiSelectFrame(
                        selected = selected == style,
                        onClick = { onSelect(style) },
                        label = label,
                        modifier = Modifier.width(96.dp).height(128.dp),
                    ) {
                        val backdrop = rememberMochiBackdrop(MochiDefaults.groupedBackground())
                        Box(Modifier.fillMaxSize()) {
                            Column(
                                Modifier.fillMaxSize().mochiBackdropSource(backdrop)
                                    .background(MochiDefaults.groupedBackground()).padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.fillMaxWidth().height(32.dp).background(MochiTheme.colorScheme.primaryContainer))
                                Box(Modifier.fillMaxWidth().height(32.dp).background(MochiTheme.colorScheme.secondaryContainer))
                                Box(Modifier.fillMaxWidth().height(32.dp).background(MochiTheme.colorScheme.tertiaryContainer))
                            }
                            MochiGlassSurface(
                                modifier = Modifier.align(Alignment.Center).size(52.dp),
                                material = MochiGlass(style = style),
                                backdrop = backdrop,
                                cornerRadius = 26.dp,
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    MochiLucideIcon("message-circle", contentDescription = null)
                                }
                            }
                        }
                    }
                    Text(label, style = MochiTheme.textStyles.footnote)
                    MochiSelectionCheck(selected == style)
                }
            }
        }
    }
}

@Composable
internal fun MochiPalettePreview(surfaces: Boolean = false) {
    val cs = MochiTheme.colorScheme
    val swatches: List<Triple<Int, Color, Color>> = if (surfaces) listOf(
        Triple(R.string.setting_mochi_surface_lowest, cs.surfaceContainerLowest, cs.onSurface),
        Triple(R.string.setting_mochi_surface_low, cs.surfaceContainerLow, cs.onSurface),
        Triple(R.string.setting_mochi_surface_default, cs.surfaceContainer, cs.onSurface),
        Triple(R.string.setting_mochi_surface_high, cs.surfaceContainerHigh, cs.onSurface),
        Triple(R.string.setting_mochi_surface_highest, cs.surfaceContainerHighest, cs.onSurface),
    ) else listOf(
        Triple(R.string.setting_mochi_primary, cs.primary, cs.onPrimary),
        Triple(R.string.setting_mochi_primary_container, cs.primaryContainer, cs.onPrimaryContainer),
        Triple(R.string.setting_mochi_secondary, cs.secondary, cs.onSecondary),
        Triple(R.string.setting_mochi_secondary_container, cs.secondaryContainer, cs.onSecondaryContainer),
        Triple(R.string.setting_mochi_tertiary, cs.tertiary, cs.onTertiary),
        Triple(R.string.setting_mochi_tertiary_container, cs.tertiaryContainer, cs.onTertiaryContainer),
    )
    MochiListSection(header = stringResource(if (surfaces) R.string.setting_mochi_surfaces else R.string.setting_mochi_palette_preview)) {
        swatches.forEach { (label, color, foreground) ->
            MochiListRow(
                title = stringResource(label),
                modifier = Modifier.background(color),
                colors = ui.feice.mochi.list.MochiListDefaults.colors(
                    container = color,
                    content = foreground,
                    divider = Color.Transparent,
                ),
            )
        }
    }
}
