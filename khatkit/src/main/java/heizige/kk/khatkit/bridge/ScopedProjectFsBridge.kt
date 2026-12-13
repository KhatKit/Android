package heizige.kk.khatkit.bridge

/** Implemented only by a project explicitly attached to this AI invocation. */
fun interface ProjectOperations {
    fun executeProject(method: String, request: Map<String, Any?>, ui: UiBridge?): Map<String, Any?>
}

/** Keep the reflected surface narrow. Never expose an arbitrary operation dispatcher to a card. */
class ScopedProjectFsBridge(
    override val context: BridgeContext,
    delegate: FsBridge,
    private val operations: ProjectOperations,
    private val ui: UiBridge?,
) : FsBridge by delegate, ContextAwareBridge {
    private fun call(method: String, request: Map<String, Any?>) =
        operations.executeProject(method, request, ui.takeUnless { context.policy("ui.confirm") == "deny" })

    fun projectRead(request: Map<String, Any?>) = call("projectRead", request)
    fun editPreview(request: Map<String, Any?>) = call("editPreview", request)
    fun editApply(request: Map<String, Any?>) = call("editApply", request)
    fun fileMove(request: Map<String, Any?>) = call("fileMove", request)
    fun fileDelete(request: Map<String, Any?>) = call("fileDelete", request)
    fun symbolSearch(request: Map<String, Any?>) = call("symbolSearch", request)
    fun references(request: Map<String, Any?>) = call("references", request)
    fun gitStatus(request: Map<String, Any?>) = call("gitStatus", request)
    fun gitDiff(request: Map<String, Any?>) = call("gitDiff", request)
    fun verify(request: Map<String, Any?>) = call("verify", request)
    fun snapshot(request: Map<String, Any?>) = call("snapshot", request)
    fun rollbackPreview(request: Map<String, Any?>) = call("rollbackPreview", request)
    fun rollbackApply(request: Map<String, Any?>) = call("rollbackApply", request)
    fun memorySave(request: Map<String, Any?>) = call("memorySave", request)
    fun memorySearch(request: Map<String, Any?>) = call("memorySearch", request)
    fun taskResume(request: Map<String, Any?>) = call("taskResume", request)
}
