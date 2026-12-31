package heizige.kk.khatkit.dependency

import android.app.Activity
import java.lang.ref.WeakReference

/** A dependency loaded after onResume cannot observe the current resume event. */
object DependencyActivity {
    @Volatile private var resumed: WeakReference<Activity>? = null
    fun current(): Activity? = resumed?.get()
    fun onResume(activity: Activity) { resumed = WeakReference(activity) }
    fun onPause(activity: Activity) {
        if (current() === activity) resumed = null
    }
}
