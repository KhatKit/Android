package heizige.kk.khatkit.app.feature.chat

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.tools.AgentDevicePolicy
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import kotlin.uuid.Uuid

@Composable
internal fun DeviceAwarenessPrompt(id: Uuid) {
    val context = LocalContext.current
    val policy = remember(id) { AgentDevicePolicy(context, id) }
    var visible by remember(policy) { mutableStateOf(!policy.configured) }
    fun decide(allow: Boolean) {
        if (allow) policy.save(AgentDevicePolicy.PERSONAL_DEFAULTS) else policy.initialize(personal = false)
        visible = false
    }
    MochiDialog(
        visible = visible,
        title = stringResource(R.string.agent_awareness_question),
        message = stringResource(R.string.agent_awareness_message),
        onDismissRequest = { decide(false) },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel) { decide(false) },
            MochiDialogAction(stringResource(R.string.confirm)) { decide(true) },
        ),
    )
}
