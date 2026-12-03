package com.localllm.desktop

import com.localllm.android.engine.GenerationChunk
import com.localllm.android.engine.McpTool
import com.localllm.android.engine.McpToolCallResult
import com.localllm.android.model.Conversation
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.model.PromptTemplateType
import com.localllm.android.model.ToolCallTemplate
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineLaunchSupport
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.mcp.RemoteMcpClient
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopSettingsStore
import com.localllm.desktop.state.DesktopTurnRunner
import com.localllm.shared.core.crypto.AesGcmCipher
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

class DesktopMtpAndMcpTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `engine launch support emits model-draft and spec-type for mtp and external drafter overrides`() {
        val dir = temp.newFolder("mtp_launch")
        val binary = File(dir, "llama-server").apply { writeText("stub") }
        val mainFile = File(dir, "custom-q4.gguf").apply { writeBytes(ggufStub()) }
        val mtpDraft = File(dir, "mtp-gemma-4-E4B-it-Q8_0.gguf").apply { writeBytes(ggufStub()) }
        val globalDraft = File(dir, "Qwen3.5-0.8B-Q4_K_M.gguf").apply { writeBytes(ggufStub()) }

        val customModel = LlmModel(
            id = "ext-custom",
            name = "External Custom",
            repoId = "local",
            fileName = mainFile.name,
            runtimeType = ModelRuntimeType.LLAMA_CPP,
            promptTemplateType = PromptTemplateType.CHATML,
            sizeBytes = mainFile.length(),
            localFilePath = mainFile.absolutePath
        )

        // 1) Per-model override for an externally downloaded model with MTP filename
        val prefsOverride = DesktopPreferences(
            modelDrafterOverrides = mapOf(mainFile.absolutePath to mtpDraft.absolutePath)
        )
        val cmdOverride = EngineLaunchSupport.buildLaunchCommand(
            kind = DesktopEngineKind.LLAMA_CPP,
            binary = binary,
            model = customModel,
            settings = GenerationSettings(enableMtp = true),
            prefs = prefsOverride,
            port = 18080
        )
        assertTrue(cmdOverride.contains("--model-draft"))
        assertEquals(mtpDraft.absolutePath, cmdOverride[cmdOverride.indexOf("--model-draft") + 1])
        assertTrue(cmdOverride.contains("--spec-type"))
        assertEquals("draft-mtp", cmdOverride[cmdOverride.indexOf("--spec-type") + 1])

        // 2) Global activeDrafterPath fallback (generic draft model without draft-mtp spec-type)
        val prefsGlobal = DesktopPreferences(activeDrafterPath = globalDraft.absolutePath)
        val cmdGlobal = EngineLaunchSupport.buildLaunchCommand(
            kind = DesktopEngineKind.LLAMA_CPP,
            binary = binary,
            model = customModel,
            settings = GenerationSettings(enableMtp = true),
            prefs = prefsGlobal,
            port = 18080
        )
        assertTrue(cmdGlobal.contains("--model-draft"))
        assertEquals(globalDraft.absolutePath, cmdGlobal[cmdGlobal.indexOf("--model-draft") + 1])
        assertFalse(cmdGlobal.contains("--spec-type"))

        // 3) Disabled enableMtp suppresses drafter flags
        val cmdDisabled = EngineLaunchSupport.buildLaunchCommand(
            kind = DesktopEngineKind.LLAMA_CPP,
            binary = binary,
            model = customModel,
            settings = GenerationSettings(enableMtp = false),
            prefs = prefsOverride,
            port = 18080
        )
        assertFalse(cmdDisabled.contains("--model-draft"))
    }

    @Test
    fun `local model scanner skips standalone mtp drafters and attaches sibling drafter`() {
        val dir = temp.newFolder("scanner_mtp")
        val mainFile = File(dir, "gemma-4-E4B-it-Q4_K_M.gguf").apply { writeBytes(ggufStub()) }
        val drafterFile = File(dir, "mtp-gemma-4-E4B-it-Q8_0.gguf").apply { writeBytes(ggufStub()) }

        val found = LocalModelScanner.scan(extraDirectories = listOf(dir), userHome = temp.newFolder("home_mtp"))
        assertEquals(1, found.size)
        val scanned = found.first()
        assertEquals(mainFile.absolutePath, scanned.file.absolutePath)
        assertTrue(scanned.model.supportsMtp)
        assertTrue(scanned.model.isMtpDownloaded)
        assertEquals(drafterFile.absolutePath, scanned.model.localMtpDrafterPath)
    }

    @Test
    fun `curated catalog includes verified mtp urls for gemma 4 and qwen models`() {
        val hw = HardwareProfile(
            osName = "Linux",
            cpuCores = 8,
            totalRamGb = 32,
            gpuName = "Test GPU",
            vramGb = 12,
            recommendedBackend = com.localllm.desktop.hardware.ComputeBackend.VULKAN
        )
        val catalog = com.localllm.desktop.hardware.DesktopModelCatalog.curatedCatalog(hw)
        val gemma = catalog.first { it.model.id == "gemma4-e4b-q4km" }.model
        assertTrue(gemma.supportsMtp)
        assertTrue(gemma.mtpDrafterUrl.contains("mtp-gemma-4-E4B-it-Q8_0.gguf"))
        assertTrue(gemma.visionTowerUrl.contains("mmproj-gemma-4-E4B-it-Q8_0.gguf"))

        val qwen14 = catalog.first { it.model.id == "qwen3.5-14b-q4km" }.model
        assertTrue(qwen14.supportsMtp)
        assertTrue(qwen14.mtpDrafterUrl.contains("Qwen3.5-0.8B-Q4_K_M.gguf"))
    }

    @Test
    fun `settings store persists per-model drafter overrides and active drafter`() {
        val store = DesktopSettingsStore(temp.root)
        val prefs = DesktopPreferences(
            activeDrafterPath = "/models/global-draft.gguf",
            modelDrafterOverrides = mapOf("/models/ext.gguf" to "/models/ext-draft.gguf")
        )
        store.save(prefs)
        val loaded = store.load()
        assertEquals("/models/global-draft.gguf", loaded.activeDrafterPath)
        assertEquals("/models/ext-draft.gguf", loaded.modelDrafterOverrides["/models/ext.gguf"])
    }

    @Test
    fun `remote mcp client connects via streamable http with bearer auth and calls tool`() = runBlocking {
        var seenAuthHeader: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/mcp") { ex ->
            seenAuthHeader = ex.requestHeaders.getFirst("Authorization")
            val bodyText = ex.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            val req = JSONObject(bodyText)
            val id = req.opt("id")
            val method = req.optString("method")
            if (id == null) {
                ex.sendResponseHeaders(202, -1)
                ex.close()
                return@createContext
            }
            val resultObj = when (method) {
                "initialize" -> JSONObject().put("protocolVersion", "2024-11-05")
                "tools/list" -> JSONObject().put(
                    "tools",
                    JSONArray().put(
                        JSONObject()
                            .put("name", "echo_weather")
                            .put("description", "Returns city weather")
                            .put("inputSchema", JSONObject().put("type", "object"))
                    )
                )
                "tools/call" -> {
                    val city = req.getJSONObject("params").getJSONObject("arguments").optString("city")
                    JSONObject().put(
                        "content",
                        JSONArray().put(JSONObject().put("type", "text").put("text", "Sunny in $city"))
                    )
                }
                else -> JSONObject()
            }
            val payload = JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", resultObj).toString()
            val bytes = payload.toByteArray(StandardCharsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.responseHeaders.add("Mcp-Session-Id", "sess-123")
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
        val client = RemoteMcpClient()
        try {
            val url = "http://127.0.0.1:${server.address.port}/mcp"
            val connectRes = client.connect(url, bearerToken = "tok-abc")
            assertTrue("Expected Streamable HTTP connect success", connectRes.isSuccess)
            assertEquals("Bearer tok-abc", seenAuthHeader)
            val tools = connectRes.getOrThrow()
            assertEquals(listOf("echo_weather"), tools.map { it.name })

            val callRes = client.callTool("echo_weather", """{"city":"Seoul"}""")
            assertTrue(callRes.isSuccess)
            assertEquals("Sunny in Seoul", callRes.text)
        } finally {
            client.disconnect()
            server.stop(0)
        }
    }

    @Test
    fun `remote mcp client blocks bearer token over plain public http`() = runBlocking {
        val client = RemoteMcpClient()
        val res = client.connect("http://mcp.public-example.org/mcp", bearerToken = "secret-token")
        assertTrue(res.isFailure)
        assertFalse(client.isConnected)
    }

    @Test
    fun `turn runner injects mcp tools executes multi-round call and saves clean final answer`() = runBlocking {
        val dir = temp.newFolder("turn_mcp")
        val key = AesGcmCipher.loadOrCreateKeyFile(File(dir, "k"))
        EncryptedConversationStore(File(dir, "c.db"), key).use { store ->
            DesktopFolderRag(File(dir, "rag.db")).use { rag ->
                val conv = Conversation(id = "c-mcp", title = "MCP Test", modelId = "m")
                store.upsertConversation(conv)
                var roundIdx = 0
                val seenToolMessages = mutableListOf<String>()
                val fakeEngine = object : SharedLlmEngine {
                    override val activeModel: LlmModel? = null
                    override val isModelLoaded: Boolean = true
                    override suspend fun loadModel(model: LlmModel, settings: GenerationSettings) = "ok"
                    override suspend fun unloadModel() {}
                    override fun stopGeneration() {}
                    override fun generateStream(
                        messages: List<EngineChatMessage>,
                        settings: GenerationSettings,
                        imagePaths: List<String>,
                        maxTokens: Int?
                    ) = flow {
                        roundIdx++
                        if (roundIdx == 1) {
                            val callXml = "<tool_call>{\"name\":\"echo_weather\",\"arguments\":{\"city\":\"Busan\"}}</tool_call>"
                            emit(GenerationChunk(callXml, false, "", callXml, 10f, 10f, 12, true))
                        } else {
                            seenToolMessages += messages.last().content
                            val answer = "Busan is sunny right now."
                            emit(GenerationChunk(answer, false, "", answer, 12f, 15f, 8, true))
                        }
                    }
                }
                val tools = listOf(McpTool("echo_weather", "Returns weather", """{"type":"object"}"""))
                DesktopTurnRunner.runTurn(
                    convId = conv.id,
                    promptText = "Busan weather?",
                    history = emptyList(),
                    attachments = emptyList(),
                    baseSystemPrompt = "",
                    settings = GenerationSettings(),
                    engine = fakeEngine,
                    folderRag = rag,
                    store = store,
                    onEvidence = {},
                    onStreaming = {},
                    onFinished = {},
                    mcpTools = tools,
                    toolTemplate = ToolCallTemplate.HERMES,
                    onInvokeTool = { call ->
                        assertEquals("echo_weather", call.name)
                        McpToolCallResult(true, "Sunny 21C in Busan", "OK")
                    }
                )
                assertEquals(2, roundIdx)
                assertTrue(seenToolMessages.single().contains("Sunny 21C in Busan"))
                val saved = store.listMessages(conv.id).last()
                assertEquals("Busan is sunny right now.", saved.content)
                assertTrue(saved.reasoning.orEmpty().contains("[MCP echo_weather]"))
            }
        }
    }

    @Test
    fun `attachments persist in encrypted store and inject file contents into llm prompt`() = runBlocking {
        val dir = temp.newFolder("att_test")
        val noteFile = File(dir, "spec.md").apply { writeText("# Offcon Spec\nZero unsolicited network calls.") }
        val key = AesGcmCipher.loadOrCreateKeyFile(File(dir, "k"))
        EncryptedConversationStore(File(dir, "c.db"), key).use { store ->
            DesktopFolderRag(File(dir, "rag.db")).use { rag ->
                val conv = Conversation(id = "c-att", title = "Attach", modelId = "m")
                store.upsertConversation(conv)
                val att = com.localllm.android.model.ChatAttachment(noteFile.absolutePath, "text/markdown", noteFile.name, false)
                val userMsg = com.localllm.android.model.ChatMessage(
                    conversationId = conv.id, role = com.localllm.android.model.MessageRole.USER, content = "Summarize this", attachment = att
                )
                store.upsertMessage(userMsg)
                val reloaded = store.listMessages(conv.id)
                assertEquals(att, reloaded.single().attachment)

                var capturedPrompt = ""
                val fakeEngine = object : SharedLlmEngine {
                    override val activeModel: LlmModel? = null
                    override val isModelLoaded: Boolean = true
                    override suspend fun loadModel(model: LlmModel, settings: GenerationSettings) = "ok"
                    override suspend fun unloadModel() {}
                    override fun stopGeneration() {}
                    override fun generateStream(
                        messages: List<EngineChatMessage>,
                        settings: GenerationSettings,
                        imagePaths: List<String>,
                        maxTokens: Int?
                    ) = flow {
                        capturedPrompt = messages.last().content
                        emit(GenerationChunk("Done", false, "", "Done", 10f, 10f, 4, true))
                    }
                }
                DesktopTurnRunner.runTurn(
                    convId = conv.id,
                    promptText = "Summarize this",
                    history = reloaded,
                    attachments = listOf(att),
                    baseSystemPrompt = "",
                    settings = GenerationSettings(),
                    engine = fakeEngine,
                    folderRag = rag,
                    store = store,
                    onEvidence = {},
                    onStreaming = {},
                    onFinished = {}
                )
                assertTrue(capturedPrompt.contains("[Attached file: spec.md]"))
                assertTrue(capturedPrompt.contains("Zero unsolicited network calls."))
                assertTrue(capturedPrompt.contains("Summarize this"))
            }
        }
    }

    @Test
    fun `turn runner preserves a single stable message id across all streaming updates and final save`() = runBlocking {
        val dir = temp.newFolder("stable_id_test")
        val key = AesGcmCipher.loadOrCreateKeyFile(File(dir, "k"))
        EncryptedConversationStore(File(dir, "c.db"), key).use { store ->
            DesktopFolderRag(File(dir, "rag.db")).use { rag ->
                val conv = Conversation(id = "c-stable", title = "Stable", modelId = "m")
                store.upsertConversation(conv)
                val fakeEngine = object : SharedLlmEngine {
                    override val activeModel: LlmModel? = null
                    override val isModelLoaded: Boolean = true
                    override suspend fun loadModel(model: LlmModel, settings: GenerationSettings) = "ok"
                    override suspend fun unloadModel() {}
                    override fun stopGeneration() {}
                    override fun generateStream(
                        messages: List<EngineChatMessage>,
                        settings: GenerationSettings,
                        imagePaths: List<String>,
                        maxTokens: Int?
                    ) = flow {
                        emit(GenerationChunk("a", true, "step 1", "", 10f, 10f, 1, false))
                        kotlinx.coroutines.delay(60L)
                        emit(GenerationChunk("b", true, "step 1 step 2", "", 12f, 10f, 2, false))
                        kotlinx.coroutines.delay(60L)
                        emit(GenerationChunk("ans", false, "step 1 step 2", "Final answer", 15f, 10f, 5, true))
                    }
                }
                val streamingIds = mutableListOf<String>()
                DesktopTurnRunner.runTurn(
                    convId = conv.id,
                    promptText = "Think please",
                    history = emptyList(),
                    attachments = emptyList(),
                    baseSystemPrompt = "",
                    settings = GenerationSettings(),
                    engine = fakeEngine,
                    folderRag = rag,
                    store = store,
                    onEvidence = {},
                    onStreaming = { msg -> if (msg != null) streamingIds += msg.id },
                    onFinished = {},
                    messageId = "fixed-turn-id"
                )
                assertTrue("Expected >= 2 streaming emissions, got $streamingIds", streamingIds.size >= 2)
                assertTrue(streamingIds.all { it == "fixed-turn-id" })
                assertEquals("fixed-turn-id", store.listMessages(conv.id).last().id)
            }
        }
    }

    private fun ggufStub(): ByteArray =
        byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()) + ByteArray(1_100_000)
}
