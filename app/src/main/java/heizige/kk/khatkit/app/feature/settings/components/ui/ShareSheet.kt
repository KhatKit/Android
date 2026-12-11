package heizige.kk.khatkit.app.feature.settings.components.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.core.ui.components.ui.KhatKitShareSheet
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.icons.social.iosShare
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.uikit.mochi.Toast
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiShareAction
import ui.feice.mochi.basic.MochiSharePreview
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.MochiTheme
import kotlin.io.encoding.Base64

@Composable
fun ShareSheet(
    state: ShareSheetState,
) {
    val context = LocalContext.current
    val provider = state.currentProvider
    val payload = remember(provider) { provider?.encodeForShare().orEmpty() }
    val qrState = rememberMochiSheetState()
    val noShareApp = stringResource(R.string.setting_page_no_share_app)
    val copied = stringResource(R.string.copied)

    KhatKitShareSheet(
        visible = state.isShow,
        onDismissRequest = state::dismiss,
        preview = MochiSharePreview(
            title = provider?.name.orEmpty(),
            subtitle = stringResource(R.string.share_sheet_provider_configuration),
            thumbnail = { AutoAIIcon(name = provider?.name.orEmpty()) },
        ),
        actions = persistentListOf(
            MochiShareAction(
                id = "provider.system-share",
                label = stringResource(R.string.export_share),
                subtitle = stringResource(R.string.export_share_desc),
                icon = { tint -> MochiLucideIcon("share-2", tint = tint) },
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, payload)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(intent, null))
                    }.onFailure {
                        Toast.show(noShareApp, isError = true)
                    }
                },
            ),
            MochiShareAction(
                id = "provider.copy",
                label = stringResource(R.string.copy),
                icon = { tint -> MochiLucideIcon("copy", tint = tint) },
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(provider?.name, payload))
                    Toast.show(copied)
                },
            ),
            MochiShareAction(
                id = "provider.qr-code",
                label = stringResource(R.string.share_sheet_qr_code),
                icon = { tint -> MochiLucideIcon("qr-code", tint = tint) },
                onClick = qrState::show,
            ),
        ),
    )

    // A full-size code remains scannable; the compact content preview never exposes credentials.
    PrimaryBottomSheet(
        state = qrState,
        title = stringResource(R.string.share_sheet_qr_code),
        imageVector = iosShare,
        onDismiss = qrState::hide,
    ) {
        if (payload.isNotEmpty()) {
            QRCode(
                value = payload,
                modifier = Modifier
                    .clip(MochiTheme.shapes.large)
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        }
    }
}

fun ProviderSetting.encodeForShare(): String {
    return buildString {
        append("ai-provider:")
        append("v1:")

        val value = JsonInstant.encodeToString(this@encodeForShare.copyProvider(models = emptyList()))
        append(Base64.encode(value.encodeToByteArray()))
    }
}

fun decodeProviderSetting(value: String): ProviderSetting {
    require(value.startsWith("ai-provider:v1:")) { "Invalid provider setting string" }

    // 去掉前缀
    val base64Str = value.removePrefix("ai-provider:v1:")

    // Base64解码
    val jsonBytes = Base64.decode(base64Str)
    val jsonStr = jsonBytes.decodeToString()

    return JsonInstant.decodeFromString<ProviderSetting>(jsonStr)
}

class ShareSheetState {
    private var show by mutableStateOf(false)
    val isShow get() = show

    private var provider by mutableStateOf<ProviderSetting?>(null)
    val currentProvider get() = provider

    fun show(provider: ProviderSetting) {
        this.show = true
        this.provider = provider
    }

    fun dismiss() {
        this.show = false
    }
}

@Composable
fun rememberShareSheetState(): ShareSheetState {
    return remember { ShareSheetState() }
}
