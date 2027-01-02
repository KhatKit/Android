package heizige.kk.khatkit.bridge.impl

import heizige.kk.khatkit.bridge.RootBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

enum class RootStatus { UNKNOWN, DISABLED, READY, STALE, NOT_GRANTED, UNAVAILABLE, TIMEOUT, ERROR }

data class RootCheck(
    val status: RootStatus,
    val checkedAt: Long? = null,
    // copy(status = STALE) retains the observation, never an execution credential.
    private val observation: RootStatus = status,
) {
    val expiredResult: RootStatus?
        get() = if (status != RootStatus.STALE || checkedAt == null) null else when (observation) {
            RootStatus.DISABLED, RootStatus.UNKNOWN, RootStatus.STALE -> null
            else -> observation
        }
}

internal class RootChecks(private val now: () -> Long, private val probe: () -> RootStatus) {
    private data class Entry(val result: RootCheck, val time: Long)
    private val entry = AtomicReference(Entry(RootCheck(RootStatus.UNKNOWN), 0L))
    private val mutex = Mutex()

    fun invalidate() { entry.set(Entry(RootCheck(RootStatus.UNKNOWN), 0L)) }

    fun backgrounded() {
        entry.updateAndGet { previous ->
            if (previous.result.checkedAt == null) previous.copy()
            else previous.copy(result = previous.result.copy(status = RootStatus.STALE))
        }
    }

    fun current(): RootCheck {
        val snapshot = entry.get()
        return if (snapshot.result.checkedAt != null && now() - snapshot.time >= 300_000L)
            snapshot.result.copy(status = RootStatus.STALE) else snapshot.result
    }

    suspend fun check(enabled: () -> Boolean): RootCheck {
        val before = entry.get()
        return mutex.withLock {
            if (!enabled()) return@withLock RootCheck(RootStatus.DISABLED)
            if (entry.get() !== before) return@withLock current()
            val result = runInterruptible(Dispatchers.IO) { probe() }
            if (!enabled()) return@withLock RootCheck(RootStatus.DISABLED)
            entry.compareAndSet(before, Entry(RootCheck(result, System.currentTimeMillis()), now()))
            current()
        }
    }
}

internal fun rootIdentity(exit: Int, uid: String): RootStatus = when {
    exit != 0 && uid.contains("denied", ignoreCase = true) -> RootStatus.NOT_GRANTED
    exit != 0 -> RootStatus.ERROR
    uid.trim() == "0" -> RootStatus.READY
    uid.trim().toIntOrNull() != null -> RootStatus.NOT_GRANTED
    else -> RootStatus.ERROR
}

/** Passive status reads never start su. Only an explicit user check may populate the cache. */
class RootBridgeImpl(private val enabled: () -> Boolean = { true }) : RootBridge {
    override fun shell(cmd: String): String {
        check(enabled() && current().status == RootStatus.READY) { "ROOT_CHECK_REQUIRED" }
        val result = try {
            runRoot(cmd, 30)
        } catch (e: Exception) {
            invalidate()
            throw e
        }
        if (result == null || result.first != 0) invalidate()
        if (result == null) return "[timeout] ROOT_TIMEOUT"
        return if (result.first == 0) result.second else "[exit ${result.first}]\n${result.second}"
    }

    companion object {
        private val checks = RootChecks(android.os.SystemClock::elapsedRealtime) {
            try {
                val result = runRoot("id -u", 5)
                if (result == null) RootStatus.TIMEOUT else rootIdentity(result.first, result.second)
            } catch (e: IOException) {
                RootStatus.UNAVAILABLE
            } catch (e: SecurityException) {
                RootStatus.NOT_GRANTED
            }
        }

        fun current() = checks.current()
        fun passive(enabled: Boolean) = if (enabled) current() else RootCheck(RootStatus.DISABLED)
        fun invalidate() = checks.invalidate()
        fun backgrounded() = checks.backgrounded()
        suspend fun verify(enabled: () -> Boolean) = checks.check(enabled)

        private fun runRoot(command: String, seconds: Long): Pair<Int, String>? {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            try {
                process.outputStream.close()
                val output = ByteArrayOutputStream()
                val reader = thread(isDaemon = true, name = "root-output") {
                    runCatching {
                        process.inputStream.use { stream ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = stream.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, minOf(count, 256 * 1024 - output.size()))
                            }
                        }
                    }
                }
                if (!process.waitFor(seconds, TimeUnit.SECONDS)) return null
                reader.join(500)
                if (reader.isAlive) return null
                return process.exitValue() to output.toString("UTF-8")
            } finally {
                if (process.isAlive) process.destroyForcibly()
                runCatching { process.inputStream.close() }
            }
        }
    }
}
