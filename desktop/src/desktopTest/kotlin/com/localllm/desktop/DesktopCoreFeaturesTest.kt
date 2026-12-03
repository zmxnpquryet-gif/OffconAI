package com.localllm.desktop

import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.DesktopEngineProvisioner
import com.localllm.desktop.engine.DesktopLlamaServerEngine
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.engine.EngineInstallOrigin
import com.localllm.desktop.engine.MultiEngineManager
import com.localllm.desktop.engine.OpenAiCompatibleStreamClient
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.hardware.HardwareDetector
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.HuggingFaceModelResolver
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.mcp.StdioMcpHost
import com.localllm.desktop.p2p.LanP2pBridge
import com.localllm.desktop.rag.DesktopFolderRag
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopSettingsStore
import com.localllm.desktop.state.DesktopTurnRunner
import com.localllm.desktop.state.DesktopWorkspaceController
import com.localllm.shared.core.crypto.AesGcmCipher
import com.localllm.shared.core.data.EncryptedConversationStore
import com.localllm.shared.core.engine.EngineChatMessage
import com.localllm.shared.core.engine.SharedLlmEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DesktopCoreFeaturesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `settings store persists theme language and encrypts secrets at rest`() {
        val store = DesktopSettingsStore(temp.root)
        val initial = DesktopPreferences(
            settings = GenerationSettings(
                darkModePreference = "light",
                themeColorName = "cyber",
                languagePreference = "ko",
                hfToken = "hf_super_secret_token"
            ),
            computeBackend = ComputeBackend.VULKAN,
            mcpBearerToken = "mcp_secret_xyz",
            watchedFolders = listOf("/tmp/docs")
        )
        store.save(initial)

        val rawJson = File(temp.root, "settings.json").readText()
        assertFalse("HF token must not appear in plaintext", rawJson.contains("hf_super_secret_token"))
        assertFalse("MCP token must not appear in plaintext", rawJson.contains("mcp_secret_xyz"))

        val reloaded = store.load()
        assertEquals("light", reloaded.settings.darkModePreference)
        assertEquals("cyber", reloaded.settings.themeColorName)
        assertEquals("ko", reloaded.settings.languagePreference)
        assertEquals("hf_super_secret_token", reloaded.settings.hfToken)
        assertEquals("mcp_secret_xyz", reloaded.mcpBearerToken)
        assertEquals(ComputeBackend.VULKAN, reloaded.computeBackend)
        assertEquals(listOf("/tmp/docs"), reloaded.watchedFolders)
    }

    @Test
    fun `local model scanner finds valid gguf files and skips corrupt files`() {
        val modelsDir = temp.newFolder("custom_models")
        val validGguf = File(modelsDir, "Qwen3.5-4B-Q4_K_M.gguf")
        validGguf.writeBytes(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()) + ByteArray(1_100_000))
        val badGguf = File(modelsDir, "corrupt.gguf")
        badGguf.writeBytes(ByteArray(1_100_000) { 0x42 })

        val found = LocalModelScanner.scan(extraDirectories = listOf(modelsDir), userHome = temp.newFolder("empty_home"))
        assertEquals(1, found.size)
        assertEquals("Qwen3.5-4B-Q4_K_M", found.first().model.name)

        val hw = HardwareDetector.detect()
        assertEquals(3, HardwareDetector.recommendModels(hw).size)
        assertTrue(HardwareDetector.curatedDesktopCatalog(hw).size >= 6)

        assertEquals("unsloth/Qwen3.5-4B-GGUF", HuggingFaceModelResolver.normalizeRepoId("https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/tree/main"))
        assertEquals("Q4_K_M", HuggingFaceModelResolver.detectQuantization("Qwen3.5-4B-Q4_K_M.gguf"))
        assertEquals("IQ4_XS", HuggingFaceModelResolver.detectQuantization("gemma-4-IQ4_XS.gguf"))
    }

    @Test
    fun `ollama manifest reader maps sha256 blob names to readable model tags`() {
        val manifests = temp.newFolder("ollama_manifests")
        val modelDir = File(manifests, "registry.ollama.ai/library/qwen3.5").apply { mkdirs() }
        File(modelDir, "4b").writeText(
            """{"layers":[{"mediaType":"application/vnd.ollama.image.model","digest":"sha256:abcdef123456"}]}"""
        )
        val resolved = LocalModelScanner.readOllamaManifestNames(manifests)
        assertEquals("qwen3.5:4b", resolved["sha256-abcdef123456"])
    }

    @Test
    fun `multi engine manager builds commands for llama cpp polystrata and vllm and supports 5 api formats`() {
        val prefs = DesktopPreferences(
            activeEngine = DesktopEngineKind.POLYSTRATA,
            polystrataVramReserveMib = 1024,
            vllmGpuMemoryUtil = 0.90f,
            vllmTensorParallel = 2
        )
        val manager = MultiEngineManager(prefsProvider = { prefs })
        val model = LlmModel("qwen", "Qwen3.6", "unsloth/Qwen3.6", "qwen.gguf", sizeBytes = 100L, localFilePath = "/models/qwen.gguf")

        val llamaCmd = manager.buildLaunchCommand(DesktopEngineKind.LLAMA_CPP, File("/usr/bin/llama-server"), model, GenerationSettings(), prefs, 8081)
        assertTrue(llamaCmd.contains("--embeddings"))

        val polyCmd = manager.buildLaunchCommand(DesktopEngineKind.POLYSTRATA, File("/opt/polystrata.py"), model, GenerationSettings(), prefs, 8082)
        assertEquals("python3", polyCmd[0])
        assertTrue(polyCmd.contains("serve"))
        assertTrue(polyCmd.contains("--vram-reserve-mib"))
        assertTrue(polyCmd.contains("1024"))

        val vllmCmd = manager.buildLaunchCommand(DesktopEngineKind.VLLM, File("/usr/bin/vllm"), model, GenerationSettings(), prefs, 8083)
        assertTrue(vllmCmd.contains("serve"))
        assertTrue(vllmCmd.contains("--tensor-parallel-size"))
        assertTrue(vllmCmd.contains("2"))

        // Verify all 6 requested API endpoint formats
        assertEquals(6, ApiEndpointFormat.entries.size)
        assertTrue(ApiEndpointFormat.OLLAMA.isOllamaNative)
        assertEquals("/api/chat", ApiEndpointFormat.OLLAMA.chatPath)
        assertEquals("http://127.0.0.1:1234", ApiEndpointFormat.LM_STUDIO.defaultBaseUrl)
        assertEquals("/health", ApiEndpointFormat.MISTRAL_RS_NATIVE.healthPath)

        val streamClient = OpenAiCompatibleStreamClient()
        assertEquals(
            listOf("qwen3.5:4b", "gemma4:e4b"),
            streamClient.parseModelList("""{"models":[{"name":"qwen3.5:4b"},{"name":"gemma4:e4b"}]}""", isOllamaNative = true)
        )
        assertEquals(
            listOf("Qwen3.6-MoE"),
            streamClient.parseModelList("""{"data":[{"id":"Qwen3.6-MoE"}]}""", isOllamaNative = false)
        )

        // Verify settings persistence for multi-engine & encrypted external API key
        val store = DesktopSettingsStore(temp.newFolder("engine_prefs"))
        store.save(
            prefs.copy(
                connectionMode = EngineConnectionMode.EXTERNAL_ENDPOINT,
                endpointFormat = ApiEndpointFormat.LM_STUDIO,
                externalBaseUrl = "http://127.0.0.1:1234",
                externalApiKey = "sk-local-secret"
            )
        )
        val raw = File(store.load().let { "" }).let { temp.root.resolve("engine_prefs/settings.json").readText() }
        assertFalse(raw.contains("sk-local-secret"))
        val loaded = store.load()
        assertEquals(DesktopEngineKind.POLYSTRATA, loaded.activeEngine)
        assertEquals(EngineConnectionMode.EXTERNAL_ENDPOINT, loaded.connectionMode)
        assertEquals(ApiEndpointFormat.LM_STUDIO, loaded.endpointFormat)
        assertEquals("sk-local-secret", loaded.externalApiKey)
    }

    @Test
    fun `bundled engine resolver prefers app resources and configures shared library path`() {
        val fakeResources = temp.newFolder("app_resources")
        val fakeManaged = temp.newFolder("managed_engines")
        val bundledBin = File(fakeResources, "engines/llama-cpp/llama-server").apply {
            parentFile.mkdirs()
            writeText("#!/bin/sh\necho ok\n")
            setExecutable(true)
        }
        val managedPoly = File(fakeManaged, "polystrata/strata-poly").apply {
            parentFile.mkdirs()
            writeText("#!/bin/sh\necho ok\n")
            setExecutable(true)
        }

        val manager = MultiEngineManager(prefsProvider = { DesktopPreferences() })
        val (llamaFile, llamaOrigin) = manager.resolveBinaryWithOrigin(
            DesktopEngineKind.LLAMA_CPP,
            DesktopPreferences(),
            resourcesDirOverride = fakeResources,
            managedEnginesRootOverride = fakeManaged
        )
        assertEquals(bundledBin.absolutePath, llamaFile?.absolutePath)
        assertEquals(EngineInstallOrigin.BUNDLED, llamaOrigin)

        val (polyFile, polyOrigin) = manager.resolveBinaryWithOrigin(
            DesktopEngineKind.POLYSTRATA,
            DesktopPreferences(),
            resourcesDirOverride = fakeResources,
            managedEnginesRootOverride = fakeManaged
        )
        assertEquals(managedPoly.absolutePath, polyFile?.absolutePath)
        assertEquals(EngineInstallOrigin.MANAGED, polyOrigin)

        val pb = ProcessBuilder(bundledBin.absolutePath)
        manager.configureLibraryEnvironment(pb, bundledBin)
        val envVal = pb.environment()["LD_LIBRARY_PATH"] ?: pb.environment()["PATH"] ?: ""
        assertTrue(envVal.contains(bundledBin.parentFile.absolutePath))

        val parsedGpu = HardwareDetector.parseLlamaListDevices(
            "Available devices:\n  Vulkan0: AMD Radeon 610M (RADV RAPHAEL_MENDOCINO) (4879 MiB, 3839 MiB free)\n"
        )
        assertEquals("AMD Radeon 610M", parsedGpu?.first)
        assertEquals(5, parsedGpu?.second)
        assertEquals(ComputeBackend.VULKAN, parsedGpu?.third)
    }

    @Test
    fun `llama server engine builds cpu compat vs gpu args and vision image payload`() {
        val modelFile = temp.newFile("demo.gguf")
        val mmprojFile = temp.newFile("mmproj-demo.gguf")
        val imgFile = temp.newFile("sample.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val model = LlmModel(
            id = "demo",
            name = "Demo",
            repoId = "local",
            fileName = "demo.gguf",
            sizeBytes = 100L,
            localFilePath = modelFile.absolutePath,
            localMmprojPath = mmprojFile.absolutePath
        )
        val engine = DesktopLlamaServerEngine({ "/usr/bin/llama-server" }, { ComputeBackend.CPU_COMPAT })
        val cpuArgs = engine.buildLaunchArgs(File("/usr/bin/llama-server"), model, GenerationSettings(gpuLayers = 99), 8081, ComputeBackend.CPU_COMPAT)
        assertTrue(cpuArgs.contains("-ngl"))
        assertEquals("0", cpuArgs[cpuArgs.indexOf("-ngl") + 1])
        assertTrue(cpuArgs.contains("--mmproj"))
        assertTrue(cpuArgs.contains("--embeddings"))

        val gpuArgs = engine.buildLaunchArgs(File("/usr/bin/llama-server"), model, GenerationSettings(gpuLayers = 40), 8081, ComputeBackend.VULKAN)
        assertEquals("40", gpuArgs[gpuArgs.indexOf("-ngl") + 1])

        val payload = engine.buildChatPayload(
            messages = listOf(EngineChatMessage("user", "Describe this image")),
            settings = GenerationSettings(),
            imagePaths = listOf(imgFile.absolutePath),
            maxTokens = 256
        )
        assertTrue(payload.toString().contains("data:image/png;base64,"))
    }

    @Test
    fun `folder rag indexes markdown and docx with fts5 and neural embeddings`() = runBlocking {
        val docsDir = temp.newFolder("rag_docs")
        File(docsDir, "architecture.md").writeText("OffconAI desktop uses BundledSQLiteDriver and FTS5 hybrid search.")

        // Create a real minimal DOCX zip archive
        val docx = File(docsDir, "spec.docx")
        ZipOutputStream(docx.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write("<w:document><w:body><w:p><w:t>Quantum encryption key rotation policy.</w:t></w:p></w:body></w:document>".toByteArray())
            zip.closeEntry()
        }

        val dbFile = File(temp.root, "rag.db")
        DesktopFolderRag(dbFile, neuralEmbedder = { text ->
            floatArrayOf(if ("quantum" in text.lowercase()) 1f else 0.1f, if ("fts5" in text.lowercase()) 1f else 0.1f)
        }).use { rag ->
            val status = rag.addAndIndexFolder(docsDir)
            assertEquals(2, status.fileCount)
            assertTrue(status.chunkCount >= 2)

            val hits = rag.hybridSearch("quantum encryption policy")
            assertTrue(hits.isNotEmpty())
            assertEquals("spec.docx", hits.first().fileName)
            assertTrue(hits.first().usedNeuralEmbedding)
        }
    }

    @Test
    fun `stdio mcp host executes initialize tools list and tool call over subprocess stdio`() = runBlocking {
        val mockServer = temp.newFile("mock_mcp.py")
        mockServer.writeText(
            """
            import json, sys
            for line in sys.stdin:
                req = json.loads(line)
                m = req.get("method")
                rid = req.get("id")
                if m == "initialize":
                    print(json.dumps({"jsonrpc":"2.0","id":rid,"result":{"serverInfo":{"name":"MockStdio"}}}), flush=True)
                elif m == "tools/list":
                    print(json.dumps({"jsonrpc":"2.0","id":rid,"result":{"tools":[{"name":"echo_tool","description":"Echo","inputSchema":{}}]}}), flush=True)
                elif m == "tools/call":
                    msg = req["params"]["arguments"].get("msg", "")
                    print(json.dumps({"jsonrpc":"2.0","id":rid,"result":{"content":[{"type":"text","text":"echo:"+msg}]}}), flush=True)
            """.trimIndent()
        )

        StdioMcpHost().use { host ->
            val startRes = host.start("python3 ${mockServer.absolutePath}")
            assertTrue("Stdio MCP start failed: ${startRes.exceptionOrNull()}", startRes.isSuccess)
            assertEquals(listOf("echo_tool"), startRes.getOrThrow().map { it.name })

            val callRes = host.callTool("echo_tool", """{"msg":"hello"}""")
            assertTrue(callRes.isSuccess)
            assertEquals("echo:hello", callRes.text)
        }
    }

    @Test
    fun `lan p2p bridge requires pin and exchanges aes gcm encrypted envelopes`() {
        val bridge = LanP2pBridge(onRagQuery = { q -> """{"answer":"hit:$q"}""" })
        val info = bridge.start(bindHost = "127.0.0.1", port = 0)
        try {
            assertEquals(6, info.pin.length)
            assertTrue(info.qrUri.startsWith("offcon://pair?"))
            val key = AesGcmCipher.keyFromBytes(Base64.getUrlDecoder().decode(info.keyBase64))
            val client = OkHttpClient()
            val base = "http://127.0.0.1:${info.port}"

            // Wrong PIN must fail with 401
            client.newCall(Request.Builder().url("$base/p2p/ping").header("X-Offcon-Pin", "000000").build()).execute().use { resp ->
                if (info.pin != "000000") assertEquals(401, resp.code)
            }

            // Correct PIN + AES-256-GCM encrypted RAG request succeeds and returns encrypted JSON
            val encReq = AesGcmCipher.encrypt("""{"query":"budget"}""", key)
            client.newCall(
                Request.Builder()
                    .url("$base/p2p/rag")
                    .header("X-Offcon-Pin", info.pin)
                    .post(encReq.toRequestBody("text/plain".toMediaType()))
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val decrypted = AesGcmCipher.decrypt(resp.body!!.string(), key)
                assertTrue(decrypted.contains("hit:budget"))
            }
        } finally {
            bridge.stop()
        }
    }

    @Test
    fun `mistral rs commands polystrata bridge and specialized engine catalog work cleanly`() {
        val prefs = DesktopPreferences(
            activeEngine = DesktopEngineKind.MISTRAL_RS,
            mistralRsIsq = "q4k",
            polystrataVramReserveMib = 1024
        )
        val manager = MultiEngineManager(prefsProvider = { prefs })

        // 1) mistral.rs GGUF, UQFF, and ISQ command generation
        val ggufModel = LlmModel("m1", "LFM3", "LiquidAI/LFM3", "LFM3.gguf", sizeBytes = 100L, localFilePath = "/models/LFM3.gguf")
        val ggufCmd = manager.buildLaunchCommand(DesktopEngineKind.MISTRAL_RS, File("/bin/mistralrs"), ggufModel, GenerationSettings(), prefs, 8090)
        assertTrue(ggufCmd.contains("-f"))
        assertTrue(ggufCmd.contains("/models/LFM3.gguf"))
        assertTrue(ggufCmd.contains("--no-ui"))

        val uqffModel = LlmModel("m2", "Qwen3.5 UQFF", "mistralrs-community/Qwen3.5-4B-UQFF", "q4k-0.uqff", sizeBytes = 100L)
        val uqffCmd = manager.buildLaunchCommand(DesktopEngineKind.MISTRAL_RS, File("/bin/mistralrs"), uqffModel, GenerationSettings(), prefs, 8091)
        assertTrue(uqffCmd.contains("--from-uqff"))
        assertTrue(uqffCmd.contains("q4k-0.uqff"))

        val isqModel = LlmModel("m3", "Qwen3 Plain", "Qwen/Qwen3-4B", "Qwen/Qwen3-4B", sizeBytes = 100L)
        val isqCmd = manager.buildLaunchCommand(DesktopEngineKind.MISTRAL_RS, File("/bin/mistralrs"), isqModel, GenerationSettings(), prefs, 8092)
        assertTrue(isqCmd.contains("--isq"))
        assertTrue(isqCmd.contains("q4k"))

        // 2) Bundled mistralrs binary resolution
        val fakeResources = temp.newFolder("mrs_resources")
        val bundledMrs = File(fakeResources, "engines/mistral-rs/mistralrs").apply {
            parentFile.mkdirs()
            writeText("#!/bin/sh\necho ok\n")
            setExecutable(true)
        }
        val (mrsFile, mrsOrigin) = manager.resolveBinaryWithOrigin(
            DesktopEngineKind.MISTRAL_RS,
            DesktopPreferences(),
            resourcesDirOverride = fakeResources,
            managedEnginesRootOverride = temp.newFolder("mrs_managed")
        )
        assertEquals(bundledMrs.absolutePath, mrsFile?.absolutePath)
        assertEquals(EngineInstallOrigin.BUNDLED, mrsOrigin)

        // 3) PolyStrata bridge launch when serve/server.py is present next to strata-poly
        val polyDir = temp.newFolder("poly_dir")
        val strataBin = File(polyDir, "strata-poly").apply { writeText("bin"); setExecutable(true) }
        val serverPy = File(polyDir, "serve/server.py").apply { parentFile.mkdirs(); writeText("# server") }
        val polyCmd = manager.buildLaunchCommand(DesktopEngineKind.POLYSTRATA, strataBin, ggufModel, GenerationSettings(), prefs, 8093)
        assertTrue(polyCmd.contains(serverPy.absolutePath))
        assertTrue(polyCmd.contains("--engine"))
        assertTrue(polyCmd.contains("strata"))
        assertTrue(File(polyDir, "strata-offcon.json").readText().contains("/models/LFM3.gguf"))

        // 4) PolyStrata GPU variant selection (AMD Radeon iGPU vs NVIDIA CUDA)
        val provisioner = DesktopEngineProvisioner(managedRoot = temp.newFolder("prov"))
        val amdHw = HardwareProfile("Linux", 8, 16, "AMD Radeon 610M", 5, ComputeBackend.VULKAN)
        val nvHw = HardwareProfile("Linux", 16, 32, "RTX 4070", 12, ComputeBackend.CUDA)
        assertTrue(provisioner.selectPolystrataUrl(false, amdHw).contains("hip-igpu"))
        assertTrue(provisioner.selectPolystrataUrl(false, nvHw).contains("cuda13"))

        // 5) Curated catalog has specialized models for all 4 engines
        val catalog = HardwareDetector.curatedDesktopCatalog(amdHw)
        val enginesInCatalog = catalog.map { it.engineKind }.toSet()
        assertEquals(DesktopEngineKind.entries.toSet(), enginesInCatalog)
        assertTrue(catalog.filter { it.isDirectDownload }.all { it.model.mainModelUrl.startsWith("https://huggingface.co/") })

        // 6) Workspace controller handles sendMessage cleanly when no model is active (no raw IllegalStateException leak)
        DesktopWorkspaceController(
            dataDir = temp.newFolder("ws_guard"),
            initialHardware = amdHw,
            userHome = temp.newFolder("empty_ws_home")
        ).use { ws ->
            ws.sendMessage("안녕?")
            val deadline = System.currentTimeMillis() + 5_000L
            while (ws.state.value.isGenerating && System.currentTimeMillis() < deadline) {
                Thread.sleep(50L)
            }
            val msgs = ws.state.value.messages
            assertTrue(msgs.size >= 2)
            assertFalse("Must not leak raw unmanaged exception", msgs.last().content.contains("No managed"))
        }

        // 7) Cancelling mid-stream preserves partial reasoning/content instead of overwriting with Socket closed
        runBlocking {
            val dir = temp.newFolder("turn_cancel")
            val key = AesGcmCipher.loadOrCreateKeyFile(File(dir, "k"))
            EncryptedConversationStore(File(dir, "c.db"), key).use { store ->
                DesktopFolderRag(File(dir, "rag.db")).use { rag ->
                    val conv = com.localllm.android.model.Conversation(id = "c-cancel", title = "Cancel", modelId = "m")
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
                            emit(
                                com.localllm.android.engine.GenerationChunk(
                                    token = "partial",
                                    isReasoning = false,
                                    currentReasoningText = "thought step 1",
                                    currentContentText = "partial answer",
                                    tps = 15f,
                                    promptSpeed = 20f,
                                    totalTokens = 42,
                                    isComplete = false
                                )
                            )
                            throw CancellationException("Stopped by user")
                        }
                    }
                    var threwCancel = false
                    try {
                        DesktopTurnRunner.runTurn(
                            convId = conv.id,
                            promptText = "hi",
                            history = emptyList(),
                            attachments = emptyList(),
                            baseSystemPrompt = "",
                            settings = GenerationSettings(),
                            engine = fakeEngine,
                            folderRag = rag,
                            store = store,
                            onEvidence = {},
                            onStreaming = {},
                            onFinished = {}
                        )
                    } catch (_: CancellationException) {
                        threwCancel = true
                    }
                    assertTrue(threwCancel)
                    val saved = store.listMessages(conv.id).last()
                    assertEquals("partial answer", saved.content)
                    assertEquals("thought step 1", saved.reasoning)
                }
            }
        }
    }
}
