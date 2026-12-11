package heizige.kk.khatkit.app.feature.onboarding

import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.LocalPageRoute
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.uikit.mochi.Md3Checkbox
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.theme.MochiTheme

/** Only welcome and consent are mandatory. Configuration and permissions belong to their use sites. */
@Composable
fun GreetingPage(onFinish: () -> Unit, onExit: () -> Unit) {
    var agreement by rememberSaveable { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    val back by rememberUpdatedState { if (agreement) agreement = false else onExit() }
    val route = LocalPageRoute.current
    val token = remember { Any() }
    DisposableEffect(route) {
        PageBackInterceptor.push(token, route) { back(); true }
        onDispose { PageBackInterceptor.pop(token) }
    }
    val barListState = rememberLazyListState()
    MochiSettingsPageScaffold(
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(barListState),
        title = if (agreement) stringResource(R.string.greeting_title_agreement)
            else stringResource(R.string.greeting_welcome_title, stringResource(R.string.app_name)),
        navigationIcon = { MochiBackButton(onClick = back) },
    ) { padding ->
        LazyColumn(
            state = barListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item {
                MochiText(
                    text = stringResource(if (agreement) R.string.greeting_agreement_text else R.string.greeting_welcome_desc),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = MochiListDefaults.RowPadding),
                )
            }
            if (agreement) {
                item {
                    MochiListSection(modifier = Modifier.padding(horizontal = MochiListDefaults.RowPadding)) {
                        MochiListRow(
                            title = stringResource(R.string.greeting_agreement_accept),
                            onClick = { accepted = !accepted },
                            leading = { Md3Checkbox(checked = accepted, onCheckedChange = null) },
                        )
                    }
                }
            }
            item {
                MochiButton(
                    onClick = { if (agreement) onFinish() else agreement = true },
                    enabled = !agreement || accepted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = MochiListDefaults.RowPadding),
                ) {
                    MochiText(stringResource(if (agreement) R.string.greeting_action_finish else R.string.greeting_action_next))
                }
            }
        }
    }
}
