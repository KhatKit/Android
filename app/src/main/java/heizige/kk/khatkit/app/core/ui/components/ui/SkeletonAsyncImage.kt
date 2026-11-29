package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.DefaultAlpha
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import heizige.kk.khatkit.uikit.mochi.KkSkeleton
import ui.feice.mochi.theme.MochiTheme

/** Coil content with the shared Mochi placeholder, retaining caller sizing and lazy/row parent data. */
@Composable
fun SkeletonAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
    alpha: Float = DefaultAlpha,
    colorFilter: ColorFilter? = null,
    shape: Shape = MochiTheme.shapes.medium,
    placeholder: Painter? = null,
    fallback: Painter? = null,
    error: Painter? = fallback,
) {
    var loading by remember(model) {
        mutableStateOf(model is String && (model.startsWith("https://") || model.startsWith("http://")))
    }
    BoxWithConstraints(modifier = modifier, propagateMinConstraints = true) {
        // KkSkeleton's Box owns the placeholder. Pass original minima through to the image so
        // adding that Box cannot change a fixed-size image's content alignment or aspect ratio.
        val imageMinWidth = minWidth
        val imageMinHeight = if (loading && minHeight == 0.dp) 96.dp else minHeight
        KkSkeleton(loading = loading, shape = shape) {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                modifier = Modifier.sizeIn(minWidth = imageMinWidth, minHeight = imageMinHeight),
                alignment = alignment,
                contentScale = contentScale,
                alpha = alpha,
                colorFilter = colorFilter,
                placeholder = placeholder,
                fallback = fallback,
                error = error,
                onLoading = { loading = true },
                onSuccess = { loading = false },
                onError = { loading = false },
            )
        }
    }
}
