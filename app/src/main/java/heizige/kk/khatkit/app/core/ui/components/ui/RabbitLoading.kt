package heizige.kk.khatkit.app.core.ui.components.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator

@Composable
fun RabbitLoadingIndicator(modifier: Modifier = Modifier) {
    KkActivityIndicator(modifier = modifier, size = 28.dp)
}
