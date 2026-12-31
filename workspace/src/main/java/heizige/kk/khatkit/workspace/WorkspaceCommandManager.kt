package heizige.kk.khatkit.workspace

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Owns command processes independently of a screen or a tool invocation.
 *
 * Log limits apply to retained bytes, never to draining the process pipes. Metadata
 * is private app storage; restarting this manager cannot reattach to old processes.
 */
class WorkspaceCommandManager(
    private val root: String,
    private val directory: File,
    private val runner: WorkspaceShellRunner,
    private val maxSessionLogBytes: Long = 2L * 1024 * 1024,
    private val maxWorkspaceLogBytes: Long = 32L * 1024 * 1024,
    private val maxSessions: Int = 128,
) : AutoCloseable {
    private class Record(
        var session: WorkspaceCommandSession,
        val directory: File,
        var process: Process? = null,
    ) {
        val lock = Any()
        var retainedBytes = File(directory, STDOUT_FILE).length() + File(directory, STDERR_FILE).length()
        var collecting = false
    }

    private val records = ConcurrentHashMap<String, Record>()
    private val storageLock = Any()
    private var retainedWorkspaceBytes = 0L
    @Volatile private var closed = false

    init {
        require(maxSessionLogBytes > 0 && maxWorkspaceLogBytes > 0 && maxSessions > 0)
        require(directory.mkdirs() || directory.isDirectory) { "Cannot create command session storage" }
        directory.listFiles().orEmpty().filter { it.isDirectory && SESSION_ID.matches(it.name) }.forEach { dir ->
            val session = readMetadata(dir) ?: return@forEach
            if (session.root != root || session.id != dir.name) return@forEach
            val restored = if (session.state == WorkspaceCommandState.RUNNING) {
                session.copy(
                    state = WorkspaceCommandState.INTERRUPTED,
                    exitCode = null,
                    finishedAt = System.currentTimeMillis(),
                    failure = "The app process ended before command completion was confirmed",
                )
            } else session
            val record = Record(restored, dir)
            records[session.id] = record
            retainedWorkspaceBytes += record.retainedBytes
            if (restored != session) persist(record)
        }
    }

    fun start(ownerId: String, context: WorkspaceShellContext, background: Boolean = false): WorkspaceCommandSession {
        require(ownerId.isNotBlank() && ownerId.length <= 512) { "Command owner is required" }
        require(context.root == root) { "Command workspace mismatch" }
        require(context.command.isNotBlank()) { "Command is required" }
        require(context.timeoutMillis in 1..MAX_COMMAND_MILLIS) { "Invalid command time limit" }
        val record = synchronized(storageLock) {
            check(!closed) { "Command manager is closed" }
            require(records.size < maxSessions) {
                "Command session limit reached; remove completed sessions before starting another command"
            }
            val id = UUID.randomUUID().toString()
            val dir = File(directory, id)
            require(dir.mkdir()) { "Cannot create command session directory" }
            Record(
                WorkspaceCommandSession(
                    id = id,
                    root = root,
                    ownerId = ownerId,
                    background = background,
                    command = context.command,
                    cwd = context.cwd,
                    state = WorkspaceCommandState.RUNNING,
                    startedAt = System.currentTimeMillis(),
                ),
                dir,
            ).also {
                it.collecting = true
                persist(it, required = true)
                records[id] = it
            }
        }
        val initial = snapshot(record)
        Thread({ execute(record, context) }, "workspace-command-${initial.id}").apply {
            isDaemon = true
            start()
        }
        return initial
    }

    fun read(
        ownerId: String,
        sessionId: String,
        stdoutOffset: Long = 0,
        stderrOffset: Long = 0,
        maxBytes: Int = DEFAULT_READ_BYTES,
    ): WorkspaceCommandRead {
        require(maxBytes in 4..MAX_READ_BYTES) { "Invalid command log read size" }
        val record = ownedRecord(ownerId, sessionId)
        return synchronized(record.lock) {
            val terminal = !record.collecting || record.session.truncated
            val out = File(record.directory, STDOUT_FILE)
            val err = File(record.directory, STDERR_FILE)
            val stdout = readChunk(out, stdoutOffset, maxBytes, terminal)
            val stderr = readChunk(err, stderrOffset, maxBytes, terminal)
            WorkspaceCommandRead(
                session = record.session,
                stdout = stdout.first,
                stderr = stderr.first,
                nextStdoutOffset = stdout.second,
                nextStderrOffset = stderr.second,
                hasMore = stdout.second < out.length() || stderr.second < err.length(),
                logsAvailable = out.isFile && err.isFile && out.canRead() && err.canRead(),
            )
        }
    }

    fun stop(ownerId: String, sessionId: String): WorkspaceCommandSession {
        val record = ownedRecord(ownerId, sessionId)
        stopRecord(record, WorkspaceCommandState.CANCELLED)
        return snapshot(record)
    }

    fun stopAll(ownerId: String) {
        records.values.filter { snapshot(it).ownerId == ownerId }
            .forEach { stopRecord(it, WorkspaceCommandState.CANCELLED) }
    }

    fun list(ownerId: String): List<WorkspaceCommandSession> =
        listAll().filter { it.ownerId == ownerId }

    /** Internal application coordination, not a cross-owner model tool. */
    fun listAll(): List<WorkspaceCommandSession> =
        records.values.map(::snapshot).sortedBy { it.startedAt }

    fun hasRunningCommands(): Boolean =
        records.values.any { record ->
            synchronized(record.lock) {
                record.session.state == WorkspaceCommandState.RUNNING || record.process?.isAlive == true
            }
        }

    /** Explicit retention action; running records can never be removed. */
    fun remove(ownerId: String, sessionId: String): Boolean {
        val record = ownedRecord(ownerId, sessionId)
        synchronized(record.lock) {
            require(record.session.state != WorkspaceCommandState.RUNNING) { "Stop the command before removing it" }
            require(!record.collecting) { "Command output is still being collected" }
            synchronized(storageLock) {
                if (!record.directory.deleteRecursivelyNoFollow()) return false
                records.remove(sessionId, record)
                retainedWorkspaceBytes = (retainedWorkspaceBytes - record.retainedBytes).coerceAtLeast(0)
            }
        }
        return true
    }

    override fun close() {
        synchronized(storageLock) { closed = true }
        records.values.forEach { stopRecord(it, WorkspaceCommandState.INTERRUPTED) }
    }

    private fun execute(record: Record, context: WorkspaceShellContext) {
        var process: Process? = null
        try {
            val completion = WorkspaceCommandCompletion(context.command)
            val runningProcess = synchronized(record.lock) {
                if (record.session.state != WorkspaceCommandState.RUNNING) return
                runner.startProcess(context.copy(command = completion.guardedCommand))
                    .also { record.process = it }
            }
            process = runningProcess
            val stdout = collector(record, runningProcess.inputStream, STDOUT_FILE)
            val stderr = collector(record, runningProcess.errorStream, STDERR_FILE, completion)
            val stdin = if (context.stdin == null) {
                runCatching { runningProcess.outputStream.close() }
                null
            } else {
                Thread({
                    runCatching { runningProcess.outputStream.use { it.write(context.stdin) } }
                }, "workspace-command-stdin").apply {
                    isDaemon = true
                    start()
                }
            }
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(context.timeoutMillis)
            while (completion.exitCode == null && runningProcess.isAlive) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0) break
                runningProcess.waitFor(
                    minOf(TimeUnit.NANOSECONDS.toMillis(remaining).coerceAtLeast(1), 25),
                    TimeUnit.MILLISECONDS,
                )
            }
            val commandExitCode = completion.exitCode
            val finished = commandExitCode != null || !runningProcess.isAlive
            if (commandExitCode != null) {
                // The guardian is still live: capture identities and stop ordinary background
                // descendants before publishing EXITED and admitting another project mutation.
                runningProcess.terminateWorkspaceTree()
            } else if (!finished) {
                stopRecord(record, WorkspaceCommandState.TIMED_OUT)
            }
            stdout.join(COLLECTOR_JOIN_MILLIS)
            stderr.join(COLLECTOR_JOIN_MILLIS)
            stdin?.join(COLLECTOR_JOIN_MILLIS)
            // An escaped background child may retain a pipe. Do not leak collector threads.
            if (stdout.isAlive) runCatching { runningProcess.inputStream.close() }
            if (stderr.isAlive) runCatching { runningProcess.errorStream.close() }
            stdout.join(COLLECTOR_JOIN_MILLIS)
            stderr.join(COLLECTOR_JOIN_MILLIS)
            if (finished) {
                finish(record, WorkspaceCommandState.EXITED, commandExitCode ?: runningProcess.exitValue())
            }
        } catch (interrupted: InterruptedException) {
            stopRecord(record, WorkspaceCommandState.INTERRUPTED)
            Thread.currentThread().interrupt()
        } catch (error: Exception) {
            process?.terminateWorkspaceTree()
            finish(record, WorkspaceCommandState.INTERRUPTED, null, error.message ?: error.javaClass.simpleName)
        } finally {
            synchronized(record.lock) {
                record.process = null
                record.collecting = false
            }
        }
    }

    private fun collector(
        record: Record,
        input: InputStream,
        fileName: String,
        completion: WorkspaceCommandCompletion? = null,
    ): Thread =
        Thread({
            var output: FileOutputStream? = null
            var saveFailed = false
            try {
                try {
                    output = FileOutputStream(File(record.directory, fileName), true)
                } catch (error: Exception) {
                    saveFailed = true
                    recordLogFailure(record, error)
                }
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    val visible = if (completion == null) {
                        if (read < 0) break else buffer.copyOf(read)
                    } else if (read < 0) completion.finish() else completion.consume(buffer, read)
                    if (!saveFailed) {
                        try {
                            synchronized(record.lock) {
                                synchronized(storageLock) {
                                    val count = minOf(
                                        visible.size.toLong(),
                                        (maxSessionLogBytes - record.retainedBytes).coerceAtLeast(0),
                                        (maxWorkspaceLogBytes - retainedWorkspaceBytes).coerceAtLeast(0),
                                    ).toInt()
                                    if (count > 0) {
                                        output!!.write(visible, 0, count)
                                        output!!.flush()
                                        record.retainedBytes += count
                                        retainedWorkspaceBytes += count
                                    }
                                    if (count < visible.size && !record.session.truncated) {
                                        record.session = record.session.copy(truncated = true)
                                        persist(record)
                                    }
                                }
                            }
                        } catch (error: Exception) {
                            saveFailed = true
                            recordLogFailure(record, error)
                            runCatching { output?.close() }
                        }
                    }
                    if (read < 0) break
                }
            } catch (error: Exception) {
                // Closing a still-open pipe on a terminal command is expected.
                if (snapshot(record).state == WorkspaceCommandState.RUNNING) {
                    recordLogFailure(record, error)
                }
            } finally {
                runCatching { output?.close() }
                runCatching { input.close() }
            }
        }, "workspace-command-$fileName").apply {
            isDaemon = true
            start()
        }

    private fun recordLogFailure(record: Record, error: Exception) = synchronized(record.lock) {
        record.session = record.session.copy(
            truncated = true,
            failure = "Command log could not be retained: ${error.message ?: error.javaClass.simpleName}",
        )
        persist(record)
    }

    private fun stopRecord(record: Record, state: WorkspaceCommandState) {
        val process = synchronized(record.lock) {
            if (record.session.state != WorkspaceCommandState.RUNNING) return
            record.session = record.session.copy(
                state = state,
                exitCode = null,
                finishedAt = System.currentTimeMillis(),
            )
            persist(record)
            record.process
        }
        process?.terminateWorkspaceTree()
    }

    private fun finish(
        record: Record,
        state: WorkspaceCommandState,
        exitCode: Int?,
        failure: String? = null,
    ) = synchronized(record.lock) {
        if (record.session.state != WorkspaceCommandState.RUNNING) return@synchronized
        record.session = record.session.copy(
            state = state,
            exitCode = exitCode,
            finishedAt = System.currentTimeMillis(),
            failure = failure ?: record.session.failure,
        )
        persist(record)
    }

    private fun ownedRecord(ownerId: String, sessionId: String): Record {
        require(SESSION_ID.matches(sessionId)) { "Invalid command session ID" }
        val record = records[sessionId] ?: error("Command session not found")
        require(snapshot(record).ownerId == ownerId) { "Command session belongs to another task" }
        return record
    }

    private fun snapshot(record: Record): WorkspaceCommandSession =
        synchronized(record.lock) { record.session }

    private fun persist(record: Record, required: Boolean = false) {
        val value = record.session
        val properties = Properties().apply {
            setProperty("id", value.id)
            setProperty("root", value.root)
            setProperty("ownerId", value.ownerId)
            setProperty("background", value.background.toString())
            setProperty("command", value.command)
            setProperty("cwd", value.cwd)
            setProperty("state", value.state.name)
            setProperty("startedAt", value.startedAt.toString())
            setProperty("truncated", value.truncated.toString())
            value.finishedAt?.let { setProperty("finishedAt", it.toString()) }
            value.exitCode?.let { setProperty("exitCode", it.toString()) }
            value.failure?.let { setProperty("failure", it) }
        }
        val temp = File(record.directory, "$METADATA_FILE.tmp")
        try {
            temp.outputStream().use { properties.store(it, null) }
            Files.move(
                temp.toPath(),
                File(record.directory, METADATA_FILE).toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (error: Exception) {
            // If the filesystem cannot do an atomic replace, leave the previous metadata intact.
            record.session = record.session.copy(
                failure = "Command metadata could not be saved: ${error.message ?: error.javaClass.simpleName}",
            )
            if (required) throw error
        } finally {
            temp.delete()
        }
    }

    private fun readMetadata(dir: File): WorkspaceCommandSession? = runCatching {
        val properties = Properties().apply {
            File(dir, METADATA_FILE).inputStream().use { load(it) }
        }
        WorkspaceCommandSession(
            id = properties.getProperty("id"),
            root = properties.getProperty("root"),
            ownerId = properties.getProperty("ownerId"),
            background = properties.getProperty("background") == "true",
            command = properties.getProperty("command"),
            cwd = properties.getProperty("cwd"),
            state = WorkspaceCommandState.valueOf(properties.getProperty("state")),
            exitCode = properties.getProperty("exitCode")?.toInt(),
            startedAt = properties.getProperty("startedAt").toLong(),
            finishedAt = properties.getProperty("finishedAt")?.toLong(),
            truncated = properties.getProperty("truncated").toBoolean(),
            failure = properties.getProperty("failure"),
        )
    }.getOrNull()

    private fun readChunk(file: File, offset: Long, maxBytes: Int, terminal: Boolean): Pair<String, Long> {
        val length = file.length()
        require(offset in 0..length) { "Invalid command log offset" }
        if (length == offset) return "" to offset
        return RandomAccessFile(file, "r").use { input ->
            input.seek(offset)
            val bytes = ByteArray(minOf(maxBytes.toLong(), length - offset).toInt())
            input.readFully(bytes)
            require(offset == 0L || bytes[0].toInt() and 0xc0 != 0x80) {
                "Command log offset is inside a UTF-8 character"
            }
            var end = bytes.size
            var start = end - 1
            while (start > 0 && bytes[start].toInt() and 0xc0 == 0x80) start--
            val lead = bytes[start].toInt() and 0xff
            val width = when {
                lead and 0xf8 == 0xf0 -> 4
                lead and 0xf0 == 0xe0 -> 3
                lead and 0xe0 == 0xc0 -> 2
                else -> 1
            }
            if (start + width > end && !(terminal && offset + end == length)) end = start
            String(bytes, 0, end, Charsets.UTF_8) to (offset + end)
        }
    }

    companion object {
        const val DEFAULT_READ_BYTES = 16 * 1024
        const val MAX_READ_BYTES = 64 * 1024
        const val MAX_COMMAND_MILLIS = 24L * 60 * 60 * 1000
        private const val COLLECTOR_JOIN_MILLIS = 1_000L
        private const val METADATA_FILE = "session.properties"
        private val SESSION_ID = Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")
    }
}

private const val STDOUT_FILE = "stdout.log"
private const val STDERR_FILE = "stderr.log"
