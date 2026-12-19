package heizige.kk.khatkit.workspace

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File

/** Called on IO, while the Termux handle still owns the PTY leader. Never persist its PID. */
fun terminateTerminalTree(pid: Int, stillOwned: () -> Boolean): Boolean =
    stopTerminalTree(pid, android.os.Process.myPid(), stillOwned) { target, force ->
        try {
            Os.kill(target, if (force) OsConstants.SIGKILL else OsConstants.SIGTERM)
        } catch (e: ErrnoException) {
            if (e.errno != OsConstants.ESRCH) throw e
        }
    }

/**
 * Termux starts a new session. A shell can move jobs into separate process groups;
 * a CLI can even start another session. Capture both the session and the parent tree
 * before stopping anything, then keep the identities even across reparenting.
 */
internal fun stopTerminalTree(
    pid: Int,
    owner: Int,
    stillOwned: () -> Boolean,
    signal: (target: Int, force: Boolean) -> Unit,
): Boolean {
    if (pid <= 1 || pid == owner || !stillOwned()) return true
    val root = processIdentity(pid.toLong())
    if (root == null) {
        // The waiter may not have delivered the exit callback yet. Never target a
        // vanished leader. If procfs is hidden, Termux's setsid still isolates -pid.
        if (processIdentity(owner.toLong()) != null && !File("/proc/$pid").exists()) return true
        if (stillOwned()) signal(-pid, true)
        return false
    }
    if (root.parent != owner.toLong()) return true
    val children = linkedMapOf<Long, OwnedProcess>()
    fun OwnedProcess.alive() = processIdentity(this.pid)?.startTime == startTime
    fun capture() {
        val processes = File("/proc").list().orEmpty().mapNotNull { it.toLongOrNull()?.let(::processIdentity) }
        val byParent = processes.groupBy { it.parent }
        val pending = ArrayDeque<OwnedProcess>()
        if (root.alive() && stillOwned()) pending.add(root)
        pending.addAll(children.values.filter { it.alive() })
        if (root.session == root.pid && (root.alive() || processIdentity(root.pid) == null)) {
            pending.addAll(processes.filter { it.session == root.pid && it.pid != root.pid })
        }
        val visited = mutableSetOf<Long>()
        while (pending.isNotEmpty()) {
            val current = pending.removeFirst()
            if (!visited.add(current.pid)) continue
            if (current.pid != root.pid) children[current.pid] = current
            pending.addAll(byParent[current.pid].orEmpty())
        }
    }
    fun signalChildren(force: Boolean) {
        for (child in children.values.toList().asReversed()) {
            if (child.pid > 1 && child.pid != owner.toLong() && child.alive()) signal(child.pid.toInt(), force)
        }
    }
    capture()
    // Give the guest a chance to exit and Uproot/PRoot a chance to reap it. Killing
    // the supervisor first bypasses --kill-on-exit and leaves a live orphan.
    signalChildren(force = false)
    // If /proc enumeration is restricted we may see the leader but not its guest.
    // Never kill just that leader and lose the last handle to the private group.
    if (children.isEmpty() && root.alive() && stillOwned()) {
        if (root.group == root.pid && root.session == root.pid) signal(-pid, true)
        else signal(pid, false)
    }
    for (attempt in 1..10) {
        if (!root.alive() && children.values.none { it.alive() }) break
        Thread.sleep(25)
    }
    capture()
    signalChildren(force = true)
    if (root.alive() && stillOwned()) {
        if (root.group == root.pid && root.session == root.pid) signal(-pid, true)
        if (root.alive() && stillOwned()) signal(pid, true)
    }
    for (attempt in 1..10) {
        if (!root.alive() && children.values.none { it.alive() }) return true
        Thread.sleep(20)
    }
    return false
}
