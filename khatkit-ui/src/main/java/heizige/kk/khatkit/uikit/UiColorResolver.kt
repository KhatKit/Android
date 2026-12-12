package heizige.kk.khatkit.uikit

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Resolves the bridge color vocabulary against the current Mochi-backed theme. */
@Composable
fun resolveUiColor(value: String): Color? = nodeColor(value)
