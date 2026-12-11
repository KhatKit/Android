package heizige.kk.khatkit.app.core.ui.hooks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import heizige.kk.khatkit.app.LocalPageRoute
import heizige.kk.khatkit.app.PageBackInterceptor

/** 搜索只登记页内关闭动作，系统返回与预测性返回仍由根导航宿主分发。 */
@Composable
fun SearchBackInterceptor(
    enabled: Boolean,
    onDismiss: () -> Unit,
) {
    val route = LocalPageRoute.current
    val token = remember { Any() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(enabled, route) {
        if (enabled) {
            PageBackInterceptor.push(token, route) {
                currentOnDismiss()
                true
            }
        }
        onDispose { PageBackInterceptor.pop(token) }
    }
}
