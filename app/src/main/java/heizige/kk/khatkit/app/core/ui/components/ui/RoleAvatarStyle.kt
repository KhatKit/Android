package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import heizige.kk.khatkit.app.R
import kotlin.math.abs

/** The same stable palette used by market cards, so a role keeps one visual identity everywhere. */
val roleAvatarPalette = listOf(
    Color(0xFFC27B7B), Color(0xFFA98BC4), Color(0xFF7FA6C9), Color(0xFF7FB5AB),
    Color(0xFF9CB07C), Color(0xFFC9A06A), Color(0xFFB09287), Color(0xFF8B9BAA),
)

fun roleAvatarColor(seed: String): Color =
    roleAvatarPalette[abs(seed.hashCode()) % roleAvatarPalette.size]

fun roleAvatarColor(seed: String, override: String?): Color {
    val value = override?.trim()?.takeIf { it.isNotEmpty() }
        ?: return roleAvatarColor(seed)
    return runCatching {
        Color(android.graphics.Color.parseColor(value))
    }.getOrElse { roleAvatarColor(seed) }
}

val roleAvatarShapeNames = listOf(
    "Circle", "Arch", "Arrow", "Boom", "Bun", "Burst", "ClamShell",
    "Clover4Leaf", "Clover8Leaf", "Cookie12Sided", "Cookie4Sided",
    "Cookie6Sided", "Cookie7Sided", "Cookie9Sided", "Diamond", "Fan",
    "Flower", "Gem", "Ghostish", "Heart", "Oval", "Pentagon", "Pill",
    "PixelCircle", "PixelTriangle", "Puffy", "PuffyDiamond", "SemiCircle",
    "Slanted", "SoftBoom", "SoftBurst", "Square", "Sunny", "Triangle",
    "VerySunny",
)

@StringRes
fun roleAvatarShapeLabel(name: String): Int = when (name) {
    "Arch" -> R.string.avatar_shape_arch
    "Arrow" -> R.string.avatar_shape_arrow
    "Boom" -> R.string.avatar_shape_boom
    "Bun" -> R.string.avatar_shape_bun
    "Burst" -> R.string.avatar_shape_burst
    "ClamShell" -> R.string.avatar_shape_clam_shell
    "Clover4Leaf" -> R.string.avatar_shape_clover_4
    "Clover8Leaf" -> R.string.avatar_shape_clover_8
    "Cookie12Sided" -> R.string.avatar_shape_cookie_12
    "Cookie4Sided" -> R.string.avatar_shape_cookie_4
    "Cookie6Sided" -> R.string.avatar_shape_cookie_6
    "Cookie7Sided" -> R.string.avatar_shape_cookie_7
    "Cookie9Sided" -> R.string.avatar_shape_cookie_9
    "Diamond" -> R.string.avatar_shape_diamond
    "Fan" -> R.string.avatar_shape_fan
    "Flower" -> R.string.avatar_shape_flower
    "Gem" -> R.string.avatar_shape_gem
    "Ghostish" -> R.string.avatar_shape_ghost
    "Heart" -> R.string.avatar_shape_heart
    "Oval" -> R.string.avatar_shape_oval
    "Pentagon" -> R.string.avatar_shape_pentagon
    "Pill" -> R.string.avatar_shape_pill
    "PixelCircle" -> R.string.avatar_shape_pixel_circle
    "PixelTriangle" -> R.string.avatar_shape_pixel_triangle
    "Puffy" -> R.string.avatar_shape_puffy
    "PuffyDiamond" -> R.string.avatar_shape_puffy_diamond
    "SemiCircle" -> R.string.avatar_shape_semi_circle
    "Slanted" -> R.string.avatar_shape_slanted
    "SoftBoom" -> R.string.avatar_shape_soft_boom
    "SoftBurst" -> R.string.avatar_shape_soft_burst
    "Square" -> R.string.avatar_shape_square
    "Sunny" -> R.string.avatar_shape_sunny
    "Triangle" -> R.string.avatar_shape_triangle
    "VerySunny" -> R.string.avatar_shape_very_sunny
    else -> R.string.avatar_shape_circle
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun roleAvatarShape(name: String): Shape = when (name) {
    "Arch" -> MaterialShapes.Arch.toShape()
    "Arrow" -> MaterialShapes.Arrow.toShape()
    "Boom" -> MaterialShapes.Boom.toShape()
    "Bun" -> MaterialShapes.Bun.toShape()
    "Burst" -> MaterialShapes.Burst.toShape()
    "Circle" -> CircleShape
    "ClamShell" -> MaterialShapes.ClamShell.toShape()
    "Clover4Leaf" -> MaterialShapes.Clover4Leaf.toShape()
    "Clover8Leaf" -> MaterialShapes.Clover8Leaf.toShape()
    "Cookie12Sided" -> MaterialShapes.Cookie12Sided.toShape()
    "Cookie4Sided" -> MaterialShapes.Cookie4Sided.toShape()
    "Cookie6Sided" -> MaterialShapes.Cookie6Sided.toShape()
    "Cookie7Sided" -> MaterialShapes.Cookie7Sided.toShape()
    "Cookie9Sided" -> MaterialShapes.Cookie9Sided.toShape()
    "Diamond" -> MaterialShapes.Diamond.toShape()
    "Fan" -> MaterialShapes.Fan.toShape()
    "Flower" -> MaterialShapes.Flower.toShape()
    "Gem" -> MaterialShapes.Gem.toShape()
    "Ghostish" -> MaterialShapes.Ghostish.toShape()
    "Heart" -> MaterialShapes.Heart.toShape()
    "Oval" -> MaterialShapes.Oval.toShape()
    "Pentagon" -> MaterialShapes.Pentagon.toShape()
    "Pill" -> MaterialShapes.Pill.toShape()
    "PixelCircle" -> MaterialShapes.PixelCircle.toShape()
    "PixelTriangle" -> MaterialShapes.PixelTriangle.toShape()
    "Puffy" -> MaterialShapes.Puffy.toShape()
    "PuffyDiamond" -> MaterialShapes.PuffyDiamond.toShape()
    "SemiCircle" -> MaterialShapes.SemiCircle.toShape()
    "Slanted" -> MaterialShapes.Slanted.toShape()
    "SoftBoom" -> MaterialShapes.SoftBoom.toShape()
    "SoftBurst" -> MaterialShapes.SoftBurst.toShape()
    "Square" -> MaterialShapes.Square.toShape()
    "Sunny" -> MaterialShapes.Sunny.toShape()
    "Triangle" -> MaterialShapes.Triangle.toShape()
    "VerySunny" -> MaterialShapes.VerySunny.toShape()
    else -> CircleShape
}
