package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.core.ToolReview
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.automation.ApprovalCategory
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

internal const val DEVICE_FILE_SEARCH = "device_file_search"
internal const val DEVICE_FILE_WRITE = "device_file_write"
internal const val DEVICE_FILE_MOVE = "device_file_move"
internal const val DEVICE_FILE_DELETE = "device_file_delete"
internal const val DEVICE_FILE_RESTORE = "device_file_restore"
internal const val DEVICE_FILE_BATCH = "device_file_batch"
internal val folderTools = setOf(DEVICE_FILE_SEARCH, DEVICE_FILE_WRITE, DEVICE_FILE_MOVE, DEVICE_FILE_DELETE, DEVICE_FILE_RESTORE, DEVICE_FILE_BATCH)
private val recoveryName = Regex("KhatKit-recover-[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}")
internal class TreeFailure(val code: String) : Exception(code)
private val treeLock = Mutex()
private const val PREFIX = "folder:/"
private const val SCAN_LIMIT = 10_000

private fun String.segments(): List<String> {
    require(startsWith(PREFIX))
    val relative = removePrefix(PREFIX)
    if (relative.isEmpty()) return emptyList()
    return relative.split('/').also { require(it.size <= 32 && it.all(::validTreeName)) }
}

private fun AgentFileTree.lookup(parent: TreeEntry, name: String): TreeEntry? {
    val entries = children(parent, SCAN_LIMIT + 1)
    if (entries.size > SCAN_LIMIT) throw TreeFailure("SCAN_LIMIT")
    val matches = entries.filter { it.name.equals(name, ignoreCase = true) }
    if (matches.size > 1 || matches.singleOrNull()?.name?.let { it != name } == true) throw TreeFailure("AMBIGUOUS_NAME")
    return matches.singleOrNull()
}

private fun AgentFileTree.find(parts: List<String>): TreeEntry = parts.fold(root) { parent, name ->
    lookup(parent, name) ?: throw TreeFailure("NOT_FOUND")
}

private fun ByteArray.digest() = MessageDigest.getInstance("SHA-256").digest(this)
    .joinToString("") { "%02x".format(it) }

private suspend fun AgentFileTree.listPage(path: String, args: JsonObject, search: Boolean): JsonObject {
    val query = if (search) args.requiredString("query").also { require(it.isNotBlank() && it.length <= 256) } else ""
    val offset = args.optionalLong("offset", 0, 0, SCAN_LIMIT.toLong()).toInt()
    val limit = args.optionalLong("limit", 50, 1, 100).toInt()
    val pending = ArrayDeque<Pair<String, TreeEntry>>()
    pending.add(path to find(path.segments()))
    val entries = mutableListOf<JsonObject>()
    var visited = 0
    var matches = 0
    var capped = false
    while (pending.isNotEmpty() && matches <= offset + limit) {
        currentCoroutineContext().ensureActive()
        val (prefix, parent) = pending.removeFirst()
        if (!parent.directory) throw TreeFailure("WRONG_PATH_TYPE")
        val available = SCAN_LIMIT - visited
        val batch = children(parent, available + 1)
        val items = batch.take(available)
        if (batch.size > available) capped = true
        visited += items.size
        for (entry in items.sortedWith(compareByDescending<TreeEntry> { it.directory }.thenBy { it.name })) {
            val child = prefix.trimEnd('/') + "/" + entry.name
            if (search && entry.directory) {
                if (child.count { it == '/' } < 32) pending.add(child to entry) else capped = true
            }
            if (!entry.name.contains(query, ignoreCase = true) || matches++ < offset) continue
            if (entries.size == limit) break
            entries += buildJsonObject {
                put("path", child)
                put("name", entry.name)
                put("is_directory", entry.directory)
                entry.size?.let { put("size", it) }
            }
        }
        if (visited >= SCAN_LIMIT) {
            capped = capped || pending.isNotEmpty()
            break
        }
    }
    return buildJsonObject {
        put("entries", JsonArray(entries))
        put("scan_limit_reached", capped)
        put("has_more", matches > offset + limit)
        if (matches > offset + limit) put("next_offset", offset + limit)
    }
}

private fun AgentFileTree.readPage(path: String, args: JsonObject): JsonObject {
    val bytes = read(find(path.segments()))
    val offset = args.optionalLong("offset", 0, 0, bytes.size.toLong()).toInt()
    val limit = args.optionalLong("limit", 16384, 4, 32768).toInt()
    val page = bytes.copyOfRange(offset, minOf(offset + limit, bytes.size))
    val encoding = args.string("encoding") ?: "utf8"
    require(encoding == "utf8" || encoding == "base64")
    val text = if (encoding == "utf8") decodeFilePage(page, offset.toLong(), bytes.size.toLong()) else null
    val next = text?.nextOffset ?: (offset + page.size).toLong()
    return buildJsonObject {
        put("path", path)
        put("file_size", bytes.size)
        put("sha256", bytes.digest())
        put("encoding", encoding)
        put("offset", text?.offset ?: offset.toLong())
        put("has_more", next < bytes.size)
        if (next < bytes.size) put("next_offset", next)
        if (text != null) put("text", text.text) else put("base64", Base64.getEncoder().encodeToString(page))
    }
}

private suspend fun AgentFileTree.modify(
    name: String, path: String, args: JsonObject, verify: () -> Unit, preview: Boolean = false,
    approved: JsonElement? = null,
): JsonObject {
    val parts = path.segments()
    require(parts.isNotEmpty())
    val parent = find(parts.dropLast(1))
    val original = lookup(parent, parts.last())
    val expected = args.requiredString("expected_sha256")
    val restoring = name == DEVICE_FILE_RESTORE
    val writing = name == DEVICE_FILE_WRITE || restoring
    val deleting = name == DEVICE_FILE_DELETE
    val copying = name == DEVICE_FILE_MOVE && args["copy"] == JsonPrimitive(true)
    if (name == DEVICE_FILE_MOVE) require(args["copy"] in listOf(null, JsonPrimitive(true), JsonPrimitive(false)))
    if (original?.directory == true) throw TreeFailure("WRONG_PATH_TYPE")
    if (original == null && (!writing || expected != "absent")) throw TreeFailure("VERSION_CONFLICT")
    val before = original?.let { read(it) }
    if (before != null && before.digest() != expected) throw TreeFailure("VERSION_CONFLICT")
    val destination = if (name == DEVICE_FILE_MOVE) args.requiredString("destination") else path
    val dest = destination.segments()
    require(dest.isNotEmpty())
    val target = find(dest.dropLast(1))
    val source = if (restoring) {
        val from = args.requiredString("recovery_path").segments()
        require(from.isNotEmpty() && from.dropLast(1) == parts.dropLast(1) && recoveryName.matches(from.last()))
        require(!recoveryName.matches(parts.last()))
        find(from).also { require(!it.directory && it.id != original?.id) }
    } else null
    val change = when {
        source != null -> read(source).also {
            if (it.digest() != args.requiredString("recovery_sha256")) throw TreeFailure("VERSION_CONFLICT")
        }
        writing -> args.requiredString("text").encodeToByteArray().also { require(it.size <= 256 * 1024) }
        else -> requireNotNull(before)
    }
    val token = UUID.randomUUID().toString()
    val backupName = "KhatKit-recover-$token"
    val recovery = path.substringBeforeLast('/') + "/" + backupName
    fun requireAbsent() {
        if (lookup(target, dest.last()) != null) throw TreeFailure("DESTINATION_EXISTS")
    }
    fun checkSource() {
        verify()
        if (find(parts.dropLast(1)).id != parent.id || lookup(parent, parts.last())?.id != original?.id ||
            original != null && read(original).digest() != expected) throw TreeFailure("VERSION_CONFLICT")
        if (source != null && (lookup(parent, source.name)?.id != source.id || !read(source).contentEquals(change)))
            throw TreeFailure("VERSION_CONFLICT")
    }
    fun backup(): TreeEntry {
        if (lookup(parent, backupName) != null) throw TreeFailure("DESTINATION_EXISTS")
        checkSource()
        return rename(requireNotNull(original), backupName)
    }
    currentCoroutineContext().ensureActive()
    verify()
    if (name == DEVICE_FILE_MOVE) requireAbsent()
    val plan = buildJsonObject {
        put("action", when {
            deleting -> "recoverable_delete"
            restoring -> "restore_copy"
            writing && original == null -> "create"
            writing -> "replace_with_backup"
            copying -> "copy"
            else -> "move"
        })
        put("path", path)
        if (path != destination) put("destination", destination)
        if (restoring) put("recovery_path", args.requiredString("recovery_path"))
        if (original != null) put("previous_sha256", expected)
        put("bytes", change.size)
        put("content_sha256", change.digest())
        put("binding", JsonArray(listOf(parent.id, original?.id, target.id, source?.id).map(::JsonPrimitive))
            .toString().encodeToByteArray().digest())
    }
    if (preview) return plan
    if (approved != plan) throw TreeFailure("VERSION_CONFLICT")
    if (deleting) {
        backup()
        return buildJsonObject {
            put("ok", true); put("path", path); put("recovery_path", recovery)
            put("sha256", expected); put("recovery_sha256", expected)
        }
    }
    if (!writing || original == null) requireAbsent()
    if (!writing && !copying && target.id == parent.id) {
        checkSource()
        requireAbsent()
        rename(requireNotNull(original), dest.last())
    } else {
        verify()
        val staged = stage(target, "KhatKit-stage-$token", change)
        var saved: TreeEntry? = null
        var published = false
        try {
            if (!read(staged).contentEquals(change)) throw TreeFailure("VALIDATION_FAILED")
            currentCoroutineContext().ensureActive()
            if (find(dest.dropLast(1)).id != target.id) throw TreeFailure("VERSION_CONFLICT")
            checkSource()
            if (writing && original != null) saved = backup()
            requireAbsent()
            verify()
            rename(staged, dest.last())
            published = true
            if (!writing && !copying) {
                if (read(find(dest)).digest() != expected) throw TreeFailure("VERSION_CONFLICT")
                backup()
            }
        } catch (error: Exception) {
            if (saved != null) {
                val restored = runCatching {
                    requireAbsent()
                    rename(saved, parts.last())
                }.isSuccess
                if (!restored) return buildJsonObject {
                    put("error", "RESTORE_REQUIRED")
                    put("path", path)
                    put("recovery_path", recovery)
                    put("recovery_sha256", expected)
                }
            }
            if (published) return buildJsonObject { put("error", "COPIED_SOURCE_RETAINED"); put("path", destination) }
            throw error
        } finally {
            if (!published) runCatching { discardStage(staged) }
        }
    }
    return buildJsonObject {
        put("ok", true)
        put("path", destination)
        put("sha256", change.digest())
        if (writing && original != null || !writing && !copying && target.id != parent.id) {
            put("recovery_path", recovery)
            put("recovery_sha256", expected)
        }
    }
}

private fun batchTool() = Tool(
    DEVICE_FILE_BATCH,
    "批量整理文件。Preview and approve 1–12 independent folder:/ changes. Read hashes first. " +
        "All paths must be distinct. Recoverable deletion only. On partial failure inspect completed before retrying.",
    parameters = { InputSchema.Obj(buildJsonObject {
        putJsonObject("operations") {
            put("type", "array")
            put("minItems", 1)
            put("maxItems", 12)
            putJsonObject("items") {
                put("type", "object")
                putJsonObject("properties") {
                    put("action", workspaceStringProperty("write, move, copy or delete"))
                    put("path", workspaceStringProperty("File under folder:/"))
                    put("expected_sha256", workspaceStringProperty("sha256 or absent for create"))
                    put("destination", workspaceStringProperty("New path for copy or move"))
                    put("text", workspaceStringProperty("UTF-8 content for write"))
                }
                putJsonArray("required") { add("action"); add("path"); add("expected_sha256") }
            }
        }
    }, listOf("operations")) },
    needsApproval = { true }, execute = { error("missing folder scope") },
)

private suspend fun AgentFileTree.batch(
    args: JsonObject, preview: Boolean, verify: (String, JsonObject) -> Unit,
): JsonObject {
    val entries = args["operations"] as? JsonArray ?: throw TreeFailure("INVALID_ARGUMENT")
    require(entries.size in 1..12 && entries.toString().encodeToByteArray().size <= 256 * 1024)
    val paths = sortedSetOf(String.CASE_INSENSITIVE_ORDER)
    val edits = entries.map { entry ->
        val item = entry.jsonObject
        val action = item.requiredString("action")
        val name = when (action) {
            "write" -> DEVICE_FILE_WRITE
            "move", "copy" -> DEVICE_FILE_MOVE
            "delete" -> DEVICE_FILE_DELETE
            else -> throw TreeFailure("INVALID_ACTION")
        }
        require(paths.add(item.requiredString("path")))
        if (name == DEVICE_FILE_MOVE) require(paths.add(item.requiredString("destination")))
        name to JsonObject(item + ("copy" to JsonPrimitive(action == "copy")))
    }
    val plan = JsonArray(edits.map { (name, item) ->
        verify(name, item)
        modify(name, item.requiredString("path"), item, { verify(name, item) }, preview = true)
    })
    if (preview) return buildJsonObject { put("preview", plan) }
    if (args["preview"] != plan) throw TreeFailure("VERSION_CONFLICT")
    val completed = mutableListOf<JsonObject>()
    for ((name, item) in edits) {
        currentCoroutineContext().ensureActive()
        val result = try {
            verify(name, item)
            modify(name, item.requiredString("path"), item, { verify(name, item) }, approved = plan[completed.size])
        } catch (e: CancellationException) { throw e }
        catch (e: TreeFailure) { deviceError(e.code) }
        catch (_: SecurityException) { deviceError("PERMISSION_REVOKED") }
        catch (_: Exception) { deviceError("FILE_OPERATION_FAILED") }
        if ("error" in result) return JsonObject(result.withAgentFailure() + mapOf(
            "completed" to JsonArray(completed), "stopped_at" to JsonPrimitive(completed.size),
            "inspect_before_retry" to plan[completed.size],
            "unstarted_operations" to JsonArray(plan.drop(completed.size + 1)),
        ))
        completed += result
    }
    return buildJsonObject { put("ok", true); put("completed", JsonArray(completed)) }
}

internal fun createFolderTools(
    originals: List<Tool>,
    grant: FolderGrant?,
    open: (FolderGrant) -> AgentFileTree,
    active: () -> Boolean,
    denyDelete: () -> Boolean = { denied(ApprovalCategory.FILE_DELETE) },
    previouslySelected: Boolean = false,
): List<Tool> {
    if (grant == null) return originals.map { tool ->
        // Never reinterpret a selected-tree reference as a raw phone path.
        fun missingTree(input: JsonElement) =
            ((input as? JsonObject)?.get("path") as? JsonPrimitive)?.content?.startsWith(PREFIX) == true
        tool.copy(
            needsApproval = { input -> !missingTree(input) && tool.needsApproval(input) },
            execute = { input ->
                if (missingTree(input)) {
                    val code = if (previouslySelected) "FOLDER_REVOKED" else "FOLDER_REQUIRED"
                    listOf(UIMessagePart.Text(deviceError(code).toString()))
                } else tool.execute(input)
            },
        )
    }
    val extra = folderTools.map { name ->
        if (name == DEVICE_FILE_BATCH) return@map batchTool()
        val search = name == DEVICE_FILE_SEARCH
        Tool(name, when (name) {
            DEVICE_FILE_SEARCH -> "Search filenames recursively in the selected phone folder (搜索文件). Page via offset and limit."
            DEVICE_FILE_WRITE -> "Create or replace a UTF-8 file (写入文件), at most 256 KiB. Use expected_sha256=absent for new files. Existing files are backed up."
            DEVICE_FILE_MOVE -> "Move, rename, or copy a file (移动、重命名、复制) to a new path in the same authorized tree. Never overwrite."
            DEVICE_FILE_RESTORE -> "Restore (恢复文件) a KhatKit recovery copy in the same folder. Keep the backup and preserve any replaced file. Check both hashes first."
            else -> "Recoverably delete one file (删除文件) by renaming it to recovery_path. Restore with device_file_restore."
        }, parameters = {
            InputSchema.Obj(buildJsonObject {
                put("path", workspaceStringProperty("Use folder:/ or folder:/relative/file in the selected phone directory"))
                if (search) {
                    put("query", workspaceStringProperty("Case-insensitive filename substring"))
                    put("offset", workspaceIntegerProperty("Zero-based match", 0, 10000))
                    put("limit", workspaceIntegerProperty("Maximum matches", 1, 100))
                } else put("expected_sha256", workspaceStringProperty("Full sha256 from device_file_read, or absent for a new file"))
                if (name == DEVICE_FILE_WRITE) put("text", workspaceStringProperty("Complete replacement text"))
                if (name == DEVICE_FILE_RESTORE) {
                    put("recovery_path", workspaceStringProperty("Sibling KhatKit-recover path from the previous receipt"))
                    put("recovery_sha256", workspaceStringProperty("Digest of the recovery file to restore"))
                }
                if (name == DEVICE_FILE_MOVE) {
                    put("destination", workspaceStringProperty("New folder:/ path including filename"))
                    putJsonObject("copy") { put("type", "boolean") }
                }
            }, buildList {
                add("path")
                add(if (search) "query" else "expected_sha256")
                if (name == DEVICE_FILE_WRITE) add("text")
                if (name == DEVICE_FILE_RESTORE) { add("recovery_path"); add("recovery_sha256") }
                if (name == DEVICE_FILE_MOVE) add("destination")
            })
        }, needsApproval = { true }, execute = { error("missing folder scope") })
    }
    return (originals + extra).map { tool ->
        val name = tool.name
        fun scoped(input: JsonElement) = name in folderTools ||
            ((input as? JsonObject)?.get("path") as? JsonPrimitive)?.content?.startsWith(PREFIX) == true
        val stamp = buildJsonObject { put("directory", grant.label); put("grant", grant.token) }
        fun verify(action: String, item: JsonObject, approved: JsonObject) {
            if (!active() || approved["selected_folder"] != stamp) throw SecurityException()
            if (denyDelete() && (action == DEVICE_FILE_DELETE ||
                    action == DEVICE_FILE_MOVE && item["copy"] != JsonPrimitive(true) ||
                    (action == DEVICE_FILE_WRITE || action == DEVICE_FILE_RESTORE) && item.string("expected_sha256") != "absent"))
                throw TreeFailure("POLICY_DENIED")
        }
        tool.copy(
            description = tool.description + " For the selected phone folder, use folder:/ paths. Read returns sha256 for files up to 8 MiB.",
            parameters = {
                val schema = tool.parameters()
                if (name !in folderTools && schema is InputSchema.Obj) {
                    val path = workspaceStringProperty(
                        "Absolute Android path (e.g. /sdcard/Download) or selected phone folder: " +
                            "folder:/ for its root, folder:/sub/file.txt for a child. Not a Linux workspace path."
                    )
                    schema.copy(properties = JsonObject(schema.properties + ("path" to path)))
                } else schema
            },
            systemPrompt = { model, messages ->
                val prompt = tool.systemPrompt(model, messages)
                if (name != DEVICE_FILE_LIST) prompt else prompt +
                    " For the current user-selected phone folder (当前已选手机目录), list folder:/ directly. " +
                    "Use the exact returned folder:/ paths for children. Do not infer an absolute path or confuse it with the Linux working directory."
            },
            prepareReview = { input ->
                val stamped = if (scoped(input) && input is JsonObject) JsonObject(input + ("selected_folder" to stamp)) else input
                if (name !in folderTools || name == DEVICE_FILE_SEARCH || stamped !is JsonObject) ToolReview(stamped, true)
                else withContext(Dispatchers.IO) {
                    treeLock.withLock {
                        val plan = try {
                            verify(name, stamped, stamped)
                            val tree = open(grant)
                            if (name == DEVICE_FILE_BATCH) tree.batch(stamped, true) { action, item -> verify(action, item, stamped) }
                            else {
                                val preview = tree.modify(name, stamped.requiredString("path"), stamped,
                                    { verify(name, stamped, stamped) }, preview = true)
                                JsonObject(mapOf("preview" to preview))
                            }
                        } catch (e: CancellationException) { throw e }
                        catch (e: TreeFailure) { deviceError(e.code) }
                        catch (_: SecurityException) { deviceError("PERMISSION_REVOKED") }
                        catch (_: Exception) { deviceError("INVALID_ARGUMENT") }
                        ToolReview(JsonObject(stamped - "preview" + plan), true)
                    }
                }
            },
            execute = execute@{ input ->
                if (!scoped(input)) return@execute tool.execute(input)
                val result = withContext(Dispatchers.IO) {
                    treeLock.withLock {
                        try {
                            val args = input.jsonObject
                            verify(name, args, args)
                            val tree = open(grant)
                            if (name == DEVICE_FILE_BATCH) return@withLock tree.batch(args, false) { action, item ->
                                verify(action, item, args)
                            }
                            val path = args.requiredString("path")
                            when (name) {
                                DEVICE_FILE_LIST, DEVICE_FILE_SEARCH -> tree.listPage(path, args, name == DEVICE_FILE_SEARCH)
                                DEVICE_FILE_READ -> tree.readPage(path, args)
                                else -> tree.modify(name, path, args, { verify(name, args, args) },
                                    approved = args["preview"]).withAgentFailure()
                            }.also { verify(name, args, args) }
                        } catch (e: CancellationException) { throw e }
                        catch (e: TreeFailure) { deviceError(e.code) }
                        catch (_: SecurityException) { deviceError("PERMISSION_REVOKED") }
                        catch (_: IllegalArgumentException) { deviceError("INVALID_ARGUMENT") }
                        catch (_: java.nio.charset.CharacterCodingException) { deviceError("INVALID_UTF8") }
                        catch (_: Exception) { deviceError("FILE_OPERATION_FAILED") }
                    }
                }
                listOf(UIMessagePart.Text(result.toString()))
            },
        )
    }
}
