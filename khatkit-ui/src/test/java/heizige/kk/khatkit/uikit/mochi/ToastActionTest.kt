package heizige.kk.khatkit.uikit.mochi

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToastActionTest {
    @After
    fun clearToast() = Toast.dismiss()

    @Test
    fun actionWaitsForClickAndCompletesOnce() = runBlocking {
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            Toast.showAction("Deleted", "Undo")
        }
        assertFalse(pending.isCompleted)
        val id = requireNotNull(Toast.queue.value).id
        Toast.performAction(id)
        Toast.performAction(id)
        assertTrue(withTimeout(1000) { pending.await() })
        assertNull(Toast.queue.value)
    }

    @Test
    fun replacementDismissesOldActionAndStaleClickCannotUndo() = runBlocking {
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            Toast.showAction("Deleted", "Undo")
        }
        val oldId = requireNotNull(Toast.queue.value).id
        Toast.show("Saved")
        Toast.performAction(oldId)
        assertFalse(withTimeout(1000) { pending.await() })
        assertTrue(Toast.queue.value?.message == "Saved")
    }

    @Test
    fun timeoutDismissesWithoutPerformingAction() = runBlocking {
        assertFalse(withTimeout(1000) { Toast.showAction("Deleted", "Undo", durationMillis = 10) })
        assertNull(Toast.queue.value)
    }

    @Test
    fun cancellationDoesNotClearNewerAction() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            Toast.showAction("First deletion", "Undo")
        }
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            Toast.showAction("Second deletion", "Undo")
        }
        first.cancelAndJoin()
        val secondId = requireNotNull(Toast.queue.value).id
        Toast.performAction(secondId)
        assertTrue(withTimeout(1000) { second.await() })
        assertNull(Toast.queue.value)
    }
}
