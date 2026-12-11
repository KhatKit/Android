package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ai.CustomBodies
import heizige.kk.khatkit.app.core.ui.components.ai.CustomHeaders
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

@Composable
fun AssistantRequestPage(id: String) {
    val vm: AssistantDetailViewModel =
        hiltViewModel<AssistantDetailViewModel, AssistantDetailViewModel.Factory>(
            key = "assistant-$id",
            creationCallback = { it.create(id) },
        )
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val navController = LocalNavController.current

    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.assistant_page_tab_request),
        modifier = Modifier.imePadding(),
        navigationIcon = { MochiBackButton(onClick = { navController.popBackStack() }) },
    ) {
        item(key = "custom_headers") {
            CustomHeaders(
                headers = assistant.customHeaders,
                onUpdate = { headers ->
                    vm.update(assistant.copy(customHeaders = headers))
                },
            )
        }
        item(key = "custom_bodies") {
            CustomBodies(
                customBodies = assistant.customBodies,
                onUpdate = { bodies ->
                    vm.update(assistant.copy(customBodies = bodies))
                },
            )
        }
    }
}
