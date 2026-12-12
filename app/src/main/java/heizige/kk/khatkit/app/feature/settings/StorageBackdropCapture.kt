package heizige.kk.khatkit.app.feature.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

/** Keep a source recorded until the library removes the last closing overlay from layout. */
@Stable
internal class StorageBackdropCapture {
    private var consumers by mutableIntStateOf(0)

    val required: Boolean get() = consumers > 0

    fun acquire() {
        consumers++
    }

    fun release() {
        consumers--
    }
}

internal fun Modifier.storageBackdropConsumer(capture: StorageBackdropCapture): Modifier =
    this then StorageBackdropConsumerElement(capture)

private data class StorageBackdropConsumerElement(
    val capture: StorageBackdropCapture,
) : ModifierNodeElement<StorageBackdropConsumerNode>() {
    override fun create() = StorageBackdropConsumerNode(capture)

    override fun update(node: StorageBackdropConsumerNode) {
        if (node.capture === capture) return
        if (node.isAttached) node.capture.release()
        node.capture = capture
        if (node.isAttached) capture.acquire()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "storageBackdropConsumer"
    }
}

private class StorageBackdropConsumerNode(
    var capture: StorageBackdropCapture,
) : Modifier.Node() {
    override fun onAttach() {
        capture.acquire()
    }

    override fun onDetach() {
        capture.release()
    }
}
