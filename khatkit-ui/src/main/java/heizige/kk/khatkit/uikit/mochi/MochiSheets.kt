package heizige.kk.khatkit.uikit.mochi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.R
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.list.LocalMochiListItemSpacing

private val LocalSheetDismiss = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Shared reading toolbar: the library owns title geometry, materials and button feedback. */
@Composable
fun KkSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = LocalSheetDismiss.current,
    dismissText: String? = null,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    MochiSheetHeader(
        title = title,
        modifier = modifier,
        navigationIcon =
            navigationIcon
                ?: onDismiss?.let { dismiss ->
                    {
                        if (dismissText != null) {
                            MochiBarButton(text = dismissText, onClick = dismiss, navId = "sheet.leading")
                        } else {
                            MochiBarIconButton(onClick = dismiss, navId = "sheet.leading", contentKey = "x") {
                                Icon(
                                    rememberKkIcon("x"),
                                    contentDescription = stringResource(R.string.khatkit_close),
                                    tint = ui.feice.mochi.theme.LocalContentColor.current,
                                )
                            }
                        }
                    }
                },
        actions =
            actions
                ?: if (confirmText != null && onConfirm != null) {
                    { MochiBarButton(text = confirmText, onClick = onConfirm, enabled = confirmEnabled, navId = "sheet.trailing") }
                } else {
                    null
                },
    )
}

/**
 * Use Mochi's reading scaffold for managed text/forms. Lazy lists and editors retain one bounded viewport below the same toolbar, with no
 * second scrolling container.
 */
@Composable
fun KkSheetScaffold(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    edgeToEdgeBody: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalSheetDismiss provides onDismiss, LocalMochiListItemSpacing provides 0.dp) {
        if (scrollable) {
            MochiSheetScaffold(header = header, modifier = modifier, verticalArrangement = verticalArrangement, content = content)
        } else {
            Column(modifier.fillMaxWidth()) {
                header()
                if (edgeToEdgeBody) {
                    Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = verticalArrangement, content = content)
                } else {
                    MochiSheetContent(
                        modifier = Modifier.weight(1f, fill = false),
                        scrollable = false,
                        verticalArrangement = verticalArrangement,
                        content = content,
                    )
                }
            }
        }
    }
}
