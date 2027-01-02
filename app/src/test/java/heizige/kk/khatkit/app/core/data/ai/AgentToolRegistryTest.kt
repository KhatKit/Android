package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.tools.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AgentToolRegistryTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun pagingDoesNotEraseDenialOrTurnNullIntoAnError() {
        val manager = AgentContextManager(temporary.newFolder())
        val value = buildJsonObject {
            put("steps", "文".repeat(40000))
            put("ok", false)
            put("code", "CARD_DENIED")
            put("error", JsonNull)
        }
        val page = manager.bound(listOf(UIMessagePart.Text(value.toString()))).single() as UIMessagePart.Text
        val receipt = Json.parseToJsonElement(page.text).jsonObject
        assertEquals(JsonPrimitive(false), receipt["ok"])
        assertEquals(JsonPrimitive("CARD_DENIED"), receipt["code"])
        assertFalse("error" in receipt)
        assertFalse("steps" in receipt)
        assertTrue(UIMessagePart.Tool("flow", "khatkit__run_flow", "{}", output = listOf(page)).stopsAgentBatch())
    }

    @Test fun nestedDenialStopsDifferentApprovedEffectsButOrdinaryGuestResultsCannotStopTheBatch() {
        val launch = UIMessagePart.Tool("launch", "device_apps", "{}", approvalState = ToolApprovalState.Approved)
        val read = UIMessagePart.Tool("read", "device_info", "{}")
        for (code in listOf("CARD_DENIED", "EXECUTION_TIMEOUT", "PERMISSION_REVOKED", "UI_CONTEXT_EXPIRED")) {
            val payload = buildJsonObject {
                put("ok", false)
                put("steps", "x".repeat(16000))
                put("code", code)
            }
            val result = UIMessagePart.Tool("flow", "khatkit__run_flow", "{}",
                output = listOf(UIMessagePart.Text(payload.toString())))
            assertTrue(result.stopsAgentBatch())
            assertFalse(result.copy(toolName = "run_script").stopsAgentBatch())
            assertFalse(result.copy(toolName = "local__stats").stopsAgentBatch())
            val stopped = UIMessage.assistant("").copy(parts = listOf(result, launch, read)).cancelUnstartedCalls()
            assertEquals(result, stopped.getTools().first())
            for (tool in stopped.getTools().drop(1)) {
                assertFalse(tool.canResumeExecution)
                assertNull(tool.startedAt)
                val skipped = Json.parseToJsonElement((tool.output.single() as UIMessagePart.Text).text).jsonObject
                assertEquals(JsonPrimitive("BATCH_CANCELLED"), skipped["code"])
                assertEquals(JsonPrimitive(true), skipped["not_started"])
            }
        }
        val success = """{"ok":true,"result":{"ok":false,"code":"CARD_DENIED"}}"""
        assertFalse(read.copy(toolName = "khatkit__run_flow", output = listOf(UIMessagePart.Text(success))).stopsAgentBatch())
    }

    private suspend fun AgentToolRegistry.lookup(query: String): List<JsonObject> {
        val parts = visible().first().execute(buildJsonObject { put("query", query) })
        return Json.parseToJsonElement((parts.single() as UIMessagePart.Text).text).jsonArray.map { it.jsonObject }
    }

    @Test fun scriptDiscoveryTracksLanguageAuthorizationAndInstallSeparately() = runBlocking {
        val languages = scriptLanguages(true, emptySet())
        val schema = scriptProperties(languages, false)
        assertEquals("""["javascript"]""", schema.getValue("language").jsonObject["enum"].toString())
        assertFalse("capabilities" in schema)
        assertEquals(listOf("lua"), scriptLanguages(false, setOf(DeviceGrant.LUA)))
        val tool = Tool("run_script", "fixture", parameters = { InputSchema.Obj(schema) }, execute = { emptyList() })
        var issue = deviceError("CAPABILITY_DISABLED")
        val jsOnly = AgentToolRegistry(listOf(tool), personal = true) { if (it == DiscoveryTopic.LUA) issue else null }
        assertEquals(JsonPrimitive("CAPABILITY_DISABLED"), jsOnly.lookup("运行Lua脚本").single()["code"])
        assertFalse(jsOnly.visible().any { it.name == tool.name })
        assertEquals(JsonPrimitive(tool.name), jsOnly.lookup("js").single()["name"])
        issue = requireNotNull(luaDiscoveryIssue("not_installed"))
        val lua = jsOnly.rebind(listOf(tool.copy(parameters = {
            InputSchema.Obj(scriptProperties(listOf("lua"), false))
        })))
        val results = lua.lookup("lua")
        assertEquals(JsonPrimitive("installation_requires_approval"), results.first()["status"])
        assertEquals(JsonPrimitive("LUA_NOT_INSTALLED"), results.last()["code"])
        assertNull(luaDiscoveryIssue("cached_verified"))
        assertNull(luaDiscoveryIssue("ready"))
        assertEquals(JsonPrimitive("RUNTIME_INCOMPATIBLE"), luaDiscoveryIssue("abi_unsupported")?.get("code"))
    }

    @Test fun onlyPersonalPublicQueriesReadConfigurationAndDoNotLoadBlockedActions() = runBlocking {
        val tools = listOf("device_action", "device_capabilities").map {
            Tool(it, "fixture", parameters = { InputSchema.Obj(buildJsonObject {}) }, execute = { emptyList() })
        }
        val registry = AgentToolRegistry(tools, personal = true) {
            deviceError(when (it) {
                DiscoveryTopic.NAVIGATION -> "ACCESSIBILITY_DISCONNECTED"
                DiscoveryTopic.ROOT_CHECK -> "ROOT_APP_DISABLED"
                DiscoveryTopic.FOLDER -> "FOLDER_REVOKED"
                else -> error("unexpected lookup $it")
            })
        }
        assertEquals(JsonPrimitive("ACCESSIBILITY_DISCONNECTED"), registry.lookup("返回桌面").single()["code"])
        assertFalse(registry.visible().any { it.name == "device_action" })
        assertEquals(JsonPrimitive("ROOT_APP_DISABLED"), registry.lookup("verify_root_access").last()["code"])
        assertEquals(JsonPrimitive("FOLDER_REVOKED"), registry.lookup("整理文件").last()["code"])
        AgentToolRegistry(tools) { error("shared lookup") }.lookup("root")
        assertNull(DiscoveryTopic.from("local__lua"))
        assertNull(DiscoveryTopic.from("rootfs"))
        assertNull(DiscoveryTopic.from("evaluate"))
    }

    @Test fun deviceAndCardPermissionErrorsInvalidateTheCatalogue() {
        val failure = """{"ok":false,"code":"PERMISSION_REVOKED"}"""
        fun refresh(name: String, text: String) = UIMessagePart.Tool("call", name, "{}",
            output = listOf(UIMessagePart.Text(text))).needsCatalogueRefresh()
        assertTrue(refresh("device_file_write", failure))
        for (code in listOf("SHIZUKU_UNAVAILABLE", "BACKEND_UNAVAILABLE", "ACCESSIBILITY_DISCONNECTED",
                "POLICY_DENIED", "PERMISSION_REQUIRED", "ROOT_CHECK_REQUIRED")) {
            assertTrue(refresh("khatkit__run_flow", failure.replace("PERMISSION_REVOKED", code)))
        }
        assertFalse(refresh("khatkit__example", """{"ok":true,"code":"PERMISSION_REVOKED"}"""))
        assertFalse(refresh("run_script", failure))
        assertFalse(refresh("device_file_read", buildJsonObject { put("text", failure) }.toString()))
        assertFalse(refresh("device_info", "PERMISSION_REVOKED"))
    }

    @Test fun setupHintsNeverLoadUnavailableToolsAndStayOutOfSharedChats() = runBlocking {
        val enabled = Tool("custom", "fixture", parameters = { InputSchema.Obj(buildJsonObject {
            putJsonObject("data_key") { put("type", "array") }
        }) }, execute = { emptyList() })
        suspend fun AgentToolRegistry.find(query: String): JsonArray {
            val result = visible().first().execute(buildJsonObject { put("query", query) })
            return Json.parseToJsonElement((result.single() as UIMessagePart.Text).text).jsonArray
        }
        val personal = AgentToolRegistry(listOf(enabled), personal = true)
        val disabled = personal.find("电量").single().jsonObject
        assertEquals(JsonPrimitive("CAPABILITY_DISABLED"), disabled["code"])
        assertFalse("name" in disabled)
        assertTrue(personal.visible().none { it.name == "device_info" })
        assertEquals(JsonPrimitive("select_folder"), personal.find("整理文件").single().jsonObject["next_action"])
        assertEquals(JsonPrimitive("custom"), personal.find("array").single().jsonObject["name"])
        assertTrue(AgentToolRegistry(listOf(enabled)).find("电量").isEmpty())
        assertTrue(personal.find("khatkit__private_card").isEmpty())
        val rebound = personal.rebind(listOf(enabled.copy(name = "device_info")))
        assertEquals(JsonPrimitive("enabled"), rebound.find("电量").single().jsonObject["status"])
        assertFalse(rebound.visible().any { it.name == "custom" })
    }

    @Test fun onlyRegisteredUnexecutedProjectOperationsActivateCoding() = runBlocking {
        val tools = listOf("agent_update_plan", "workspace_read_file", "khatkit__vibe_apply_patch", "mcp__git__status")
            .map { name -> Tool(name, "fixture", parameters = { InputSchema.Obj(buildJsonObject {}, emptyList()) },
                execute = { emptyList() }) }
        val registry = AgentToolRegistry(tools)
        fun read(path: String) = UIMessagePart.Tool("id", "workspace_read_file", """{"path":"$path"}""")
        assertFalse(registry.needsProject(listOf(read("/upload/notes.txt"), read("/skills/help/SKILL.md"))))
        assertFalse(registry.needsProject(listOf(read("/workspace/src").copy(output = listOf(UIMessagePart.Text("ok"))))))
        assertFalse(registry.needsProject(listOf(UIMessagePart.Tool("x", "workspace_missing", "{}"))))
        assertTrue(registry.needsProject(listOf(read("/workspace/file"))))
        assertTrue(registry.needsProject(listOf(read("/upload/../workspace/file"))))
        assertTrue(registry.needsProject(listOf(UIMessagePart.Tool("x", "khatkit__vibe_apply_patch", "{}"))))
        registry.visible().first().execute(buildJsonObject { put("query", "mcp__git__status") })
        val rebound = registry.rebind(tools + tools.first().copy(name = "coding_update_plan"))
        assertTrue(rebound.visible().any { it.name == "mcp__git__status" })
        assertTrue(rebound.visible().any { it.name == "coding_update_plan" })
        assertFalse(rebound.visible().any { it.name == "agent_update_plan" })
    }

    @Test fun lateCardAndMcpAreDiscoveredWithOriginalSchemaAndImplementation() = runBlocking {
        val cards = (1..40).map { "khatkit__card_$it" }
        val registry = AgentToolRegistry((cards + listOf("mcp__git__status", "workspace_read_file", "khatkit__vibe_file_read"))
            .map { name -> Tool(name, "description", parameters = { InputSchema.Obj(buildJsonObject {}, listOf(name)) },
                execute = { listOf(UIMessagePart.Text(name)) }) })
        assertEquals(listOf("tool_search", "workspace_read_file"), registry.visible().map { it.name })
        assertFalse(registry.all.any { it.name == "khatkit__vibe_file_read" })
        for (name in listOf(cards.last(), "mcp__git__status")) {
            registry.visible().first().execute(buildJsonObject { put("query", name) })
            val found = registry.visible().single { it.name == name }
            assertEquals(listOf(name), (found.parameters() as InputSchema.Obj).required)
            assertEquals(name, (found.execute(buildJsonObject {}).single() as UIMessagePart.Text).text)
        }
    }

    @Test fun privatePagesRoundTripWithoutAShell() = runBlocking {
        val first = AgentContextManager(temporary.newFolder())
        val second = AgentContextManager(temporary.newFolder())
        val text = "文".repeat(4095) + "😀" + "字".repeat(34000)
        fun parse(parts: List<UIMessagePart>) = Json.parseToJsonElement((parts.single() as UIMessagePart.Text).text).jsonObject
        val ref = parse(first.bound(listOf(UIMessagePart.Text(text)))).getValue("full_output_path")
        val restored = StringBuilder()
        while (true) {
            val input = buildJsonObject { put("ref", ref); put("offset", restored.length) }
            assertTrue(runCatching { second.reader.execute(input) }.isFailure)
            val page = parse(first.reader.execute(input))
            restored.append(page.getValue("text").jsonPrimitive.content)
            if ("next_offset" !in page) break
            assertEquals(restored.length, page.getValue("next_offset").jsonPrimitive.int)
        }
        assertEquals(text, restored.toString())
    }

    @Test fun boundedReads() = runBlocking {
        val batches = mutableListOf<Int>()
        executeToolsInOrder((1..10).toList(), { true }, { it }, { batches += it.size })
        assertEquals(listOf(4, 4, 2), batches)
    }

    @Test fun oversizedScriptResultRoundTripsAsPrivateJsonPages() = runBlocking {
        val outputs = AgentContextManager(temporary.newFolder())
        val result = buildJsonObject { put("result", "汉字😀".repeat(30_000)) }.toString()
        assertTrue(result.encodeToByteArray().size > 256 * 1024)
        val bounded = (outputs.bound(listOf(UIMessagePart.Text(result))).single() as UIMessagePart.Text).text
        assertTrue(bounded.encodeToByteArray().size <= 256 * 1024)
        val preview = Json.parseToJsonElement(bounded).jsonObject
        assertEquals(JsonPrimitive(true), preview["output_truncated"])
        val ref = preview.getValue("full_output_path")
        val content = StringBuilder()
        do {
            val args = buildJsonObject { put("ref", ref); put("offset", content.length) }
            val page = (outputs.reader.execute(args).single() as UIMessagePart.Text).text
            val value = Json.parseToJsonElement(page).jsonObject
            content.append(value.getValue("text").jsonPrimitive.content)
        } while ("next_offset" in value)
        assertEquals(result, content.toString())
    }
}
