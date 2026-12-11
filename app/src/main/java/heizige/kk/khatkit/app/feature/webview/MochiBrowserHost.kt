package heizige.kk.khatkit.app.feature.webview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import heizige.kk.khatkit.app.core.data.datastore.BrowserExternalPolicy
import heizige.kk.khatkit.app.core.data.datastore.BrowserSetting
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBrowserBehavior
import ui.feice.mochi.basic.MochiBrowserDefaults
import ui.feice.mochi.basic.MochiBrowserDismissStyle
import ui.feice.mochi.basic.MochiBrowserExternalPolicy
import ui.feice.mochi.basic.MochiBrowserSheet
import ui.feice.mochi.basic.ProvideMochiBrowserUriHandler
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.mochiSheetBackdrop
import ui.feice.mochi.basic.rememberMochiBrowserState

internal fun BrowserSetting.mochiBehavior(): MochiBrowserBehavior = MochiBrowserDefaults.behavior(
    dismissStyle = if (dismissWithDone) MochiBrowserDismissStyle.Done else MochiBrowserDismissStyle.Close,
    externalPolicy = when (externalPolicy) {
        BrowserExternalPolicy.ASK -> MochiBrowserExternalPolicy.Ask
        BrowserExternalPolicy.ALLOW -> MochiBrowserExternalPolicy.Allow
        BrowserExternalPolicy.BLOCK -> MochiBrowserExternalPolicy.Block
    },
    collapseBarsOnScroll = collapseBarsOnScroll,
)

@Composable
internal fun MochiBrowserHost(
    settings: BrowserSetting,
    requestedUrl: String?,
    onRequestHandled: () -> Unit,
    content: @Composable () -> Unit,
) {
    val full = rememberMochiBrowserState()
    val half = rememberMochiBrowserState(
        detents = persistentListOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initialDetent = MochiSheetDetent.Medium,
    )
    val browser = if (settings.openHalfScreen) half else full
    val parentUriHandler = LocalUriHandler.current
    LaunchedEffect(requestedUrl) {
        requestedUrl?.let {
            if (settings.enabled) browser.open(it) else parentUriHandler.openUri(it)
            onRequestHandled()
        }
    }
    ProvideMochiBrowserUriHandler(browser) {
        val handler = LocalUriHandler.current
        CompositionLocalProvider(LocalUriHandler provides if (settings.enabled) handler else parentUriHandler) {
            Box(Modifier.fillMaxSize().mochiSheetBackdrop(browser.sheetState)) {
                content()
            }
        }
    }
    MochiBrowserSheet(full, behavior = settings.mochiBehavior())
    MochiBrowserSheet(half, behavior = settings.mochiBehavior())
}
