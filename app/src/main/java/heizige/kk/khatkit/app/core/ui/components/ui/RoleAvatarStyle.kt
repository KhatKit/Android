package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import heizige.kk.khatkit.app.R
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiSuperellipse
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.abs

/** Stable identity colors for market cards; assistant avatars use the current theme instead. */
val roleAvatarPalette = listOf(
    Color(0xFFC27B7B), Color(0xFFA98BC4), Color(0xFF7FA6C9), Color(0xFF7FB5AB),
    Color(0xFF9CB07C), Color(0xFFC9A06A), Color(0xFFB09287), Color(0xFF8B9BAA),
)

fun roleAvatarColor(seed: String): Color =
    roleAvatarPalette[abs(seed.hashCode()) % roleAvatarPalette.size]

@Immutable
data class RoleAvatarColors(val container: Color, val content: Color)

/** Theme colors by default; custom backgrounds retain a readable foreground. */
@Composable
fun roleAvatarColors(override: String? = null): RoleAvatarColors {
    val scheme = MochiTheme.colorScheme
    val customColor = remember(override) {
        override?.trim()?.takeIf(String::isNotEmpty)?.let { value ->
            runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrNull()
        }
    }
    if (customColor == null) {
        return RoleAvatarColors(scheme.secondaryContainer, scheme.onSecondaryContainer)
    }
    val contentColor = if (customColor.compositeOver(scheme.surface).luminance() > 0.179f) {
        Color.Black
    } else {
        Color.White
    }
    return RoleAvatarColors(customColor, contentColor)
}

val roleAvatarShapeNames = listOf("Circle", "Square")

/** Removed expressive shapes remain readable and display the Mochi default circle. */
fun normalizeRoleAvatarShape(name: String): String =
    name.takeIf { it in roleAvatarShapeNames } ?: "Circle"

@StringRes
fun roleAvatarShapeLabel(name: String): Int = when (normalizeRoleAvatarShape(name)) {
    "Square" -> R.string.avatar_shape_square
    else -> R.string.avatar_shape_circle
}

private val roleAvatarRoundedSquare = MochiSuperellipse()

fun roleAvatarShape(name: String): Shape = when (normalizeRoleAvatarShape(name)) {
    "Square" -> roleAvatarRoundedSquare
    else -> MochiCapsule
}
