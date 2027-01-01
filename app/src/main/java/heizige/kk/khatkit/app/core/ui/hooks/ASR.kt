package heizige.kk.khatkit.app.core.ui.hooks

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import heizige.kk.khatkit.asr.ASRController
import heizige.kk.khatkit.asr.ASRProviderSetting
import heizige.kk.khatkit.asr.ASRState
import heizige.kk.khatkit.asr.providers.DashScopeASRController
import heizige.kk.khatkit.asr.providers.GeminiTranscribeASRController
import heizige.kk.khatkit.asr.providers.MiMoASRController
import heizige.kk.khatkit.asr.providers.OpenAITranscribeASRController
import heizige.kk.khatkit.asr.providers.OpenAIRealtimeASRController
import heizige.kk.khatkit.asr.providers.SherpaASRController
import heizige.kk.khatkit.asr.providers.StepASRController
import heizige.kk.khatkit.asr.providers.VolcengineASRController
import heizige.kk.khatkit.app.core.data.datastore.AsrSetupIssue
import heizige.kk.khatkit.app.core.data.datastore.dictationIssue
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient

@Composable
fun rememberCustomAsrState(provider: ASRProviderSetting?, httpClient: OkHttpClient): CustomAsrState {
    val context = LocalContext.current.applicationContext

    // Publish the controller and its flow together. Replacing a plain field in DisposableEffect
    // left subscribers attached to the idle flow after loading or editing a provider.
    val asrState = remember(context, httpClient, provider) {
        CustomAsrStateImpl(context, httpClient, provider)
    }

    DisposableEffect(asrState) {
        onDispose {
            asrState.cleanup()
        }
    }

    return asrState
}

interface CustomAsrState {
    val setupIssue: AsrSetupIssue?
    val state: StateFlow<ASRState>
    fun start(onTranscriptChange: (String) -> Unit)
    fun stop()
    fun cleanup()
}

private class CustomAsrStateImpl(
    private val context: Context,
    private val httpClient: OkHttpClient,
    provider: ASRProviderSetting?,
) : CustomAsrState {
    override val setupIssue = provider.dictationIssue()
    private val controller = if (setupIssue == null) createController(requireNotNull(provider)) else null
    override val state: StateFlow<ASRState> = controller?.state ?: MutableStateFlow(ASRState())

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setAcceptsDelayedFocusGain(false)
        .build()

    override fun start(onTranscriptChange: (String) -> Unit) {
        if (controller == null) return
        val result = audioManager.requestAudioFocus(audioFocusRequest)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            controller.start(onTranscriptChange)
        }
    }

    override fun stop() {
        controller?.stop()
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
    }

    override fun cleanup() {
        controller?.dispose()
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
    }

    private fun createController(provider: ASRProviderSetting): ASRController = when (provider) {
        is ASRProviderSetting.OpenAIRealtime -> OpenAIRealtimeASRController(context, httpClient, provider)
        is ASRProviderSetting.DashScope -> DashScopeASRController(context, httpClient, provider)
        is ASRProviderSetting.Volcengine -> VolcengineASRController(context, httpClient, provider)
        is ASRProviderSetting.MiMo -> MiMoASRController(context, httpClient, provider)
        is ASRProviderSetting.Step -> StepASRController(context, httpClient, provider)
        is ASRProviderSetting.OpenAITranscribe -> OpenAITranscribeASRController(context, httpClient, provider)
        is ASRProviderSetting.GeminiTranscribe -> GeminiTranscribeASRController(context, httpClient, provider)
        is ASRProviderSetting.SherpaLocal -> SherpaASRController(context, provider)
    }
}
