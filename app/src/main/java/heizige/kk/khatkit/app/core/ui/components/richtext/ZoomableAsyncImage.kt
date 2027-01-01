package heizige.kk.khatkit.app.core.ui.components.richtext

import androidx.compose.foundation.clickable
import ui.feice.mochi.effect.glow.mochiPressIndication
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.DefaultAlpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.placeholder
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.ImagePreviewDialog
import heizige.kk.khatkit.app.core.ui.components.ui.LocalExportContext
import heizige.kk.khatkit.app.core.ui.theme.LocalDarkMode
import heizige.kk.khatkit.uikit.mochi.KkSkeleton
import ui.feice.mochi.theme.MochiTheme

@Composable
fun ZoomableAsyncImage(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
    alpha: Float = DefaultAlpha,
) {
    var showImageViewer by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val placeholder = if(LocalDarkMode.current) R.drawable.placeholder_dark else R.drawable.placeholder
    val export = LocalExportContext.current
    val coilModel = remember(model, placeholder, export, context) {
        ImageRequest.Builder(context)
            .data(model)
            .placeholder(placeholder)
            .crossfade(false)
            .allowHardware(!export)
            .build()
    }
    var loading by remember(model) { mutableStateOf(!model.isNullOrBlank()) }
    KkSkeleton(loading = loading, modifier = modifier, shape = MochiTheme.shapes.medium) {
        AsyncImage(
        model = coilModel,
        contentDescription = contentDescription,
        modifier = Modifier
            .then(if (loading) Modifier.fillMaxWidth().heightIn(min = 96.dp) else Modifier)
            .clickable(interactionSource = null, indication = mochiPressIndication(), enabled = !loading) {
                showImageViewer = true
            },
        contentScale = contentScale,
        alpha = alpha,
        alignment = alignment,
        onLoading = {
            loading = true
        },
        onSuccess = {
            loading = false
        },
        onError = {
            loading = false
        },
        )
    }
    if (showImageViewer) {
        ImagePreviewDialog(images = listOf(model ?: "")) {
            showImageViewer = false
        }
    }
}
