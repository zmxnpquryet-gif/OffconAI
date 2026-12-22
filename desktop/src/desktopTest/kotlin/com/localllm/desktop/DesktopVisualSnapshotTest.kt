package com.localllm.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.runBlocking
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.Conversation
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.android.model.MessageRole
import com.localllm.desktop.engine.ApiEndpointFormat
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EndpointProbeResult
import com.localllm.desktop.engine.EngineConnectionMode
import com.localllm.desktop.hardware.ComputeBackend
import com.localllm.desktop.hardware.DiscoveredLocalModel
import com.localllm.desktop.hardware.HardwareDetector
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.RemoteGgufEntry
import com.localllm.desktop.mcp.PendingDiffApproval
import com.localllm.desktop.rag.RagEvidenceChunk
import com.localllm.desktop.rag.WatchedFolderStatus
import com.localllm.desktop.state.DesktopDestination
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopUiState
import com.localllm.desktop.state.InspectorTab
import com.localllm.desktop.ui.DesktopWorkspaceScaffold
import com.localllm.desktop.ui.ModelManagerTab
import com.localllm.desktop.ui.SettingsTab
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedLanguage
import com.localllm.shared.ui.seaglass.sheet.SeaGlassDesignSheetScreen
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Mandatory Phase 4 headless Skia visual verification suite.
 * Generates the 5 canonical desktop workspace PNG snapshots under `desktop-cmp/build/visual-snapshots/`.
 */
class DesktopVisualSnapshotTest {

    private val sampleHw = HardwareProfile(
        osName = "Linux",
        cpuCores = 16,
        totalRamGb = 32,
        gpuName = "RTX 4070",
        vramGb = 12,
        recommendedBackend = ComputeBackend.CUDA
    )

    private val sampleModel = LlmModel(
        id = "qwen3.5-14b-q4km",
        name = "Qwen 3.5 14B (Q4_K_M)",
        repoId = "unsloth/Qwen3.5-14B-GGUF",
        fileName = "Qwen3.5-14B-Q4_K_M.gguf",
        sizeBytes = 9_100_000_000L,
        supportsReasoning = true,
        isDownloaded = true,
        localFilePath = "/models/Qwen3.5-14B-Q4_K_M.gguf"
    )

    private val sampleConversations = listOf(
        Conversation(id = "c1", title = "CMP Desktop Architecture Review", modelId = sampleModel.id),
        Conversation(id = "c2", title = "로컬 RAG FTS5 하이브리드 검색", modelId = sampleModel.id),
        Conversation(id = "c3", title = "llama-server Vulkan vs CUDA", modelId = sampleModel.id)
    )

    private val sampleMessages = listOf(
        ChatMessage(
            id = "m1",
            conversationId = "c1",
            role = MessageRole.USER,
            content = "Compose Multiplatform 데스크톱에서 오프라인 AES-256-GCM 암호화 저장소 구조를 요약하고 Kotlin 예시를 보여줘."
        ),
        ChatMessage(
            id = "m2",
            conversationId = "c1",
            role = MessageRole.ASSISTANT,
            reasoning = "1. `:shared-core` uses BundledSQLiteDriver + AesGcmCipher with a 12-byte random IV.\n2. Keep raw SQLite rows encrypted at rest so no plaintext leaks on disk.\n3. Show a clean Kotlin snippet with fenced code highlighting.",
            content = """
                ## Encrypted Local SQLite Architecture

                OffconAI stores every desktop conversation locally using **BundledSQLiteDriver** and **AES-256-GCM** encryption at rest — zero cloud round trips.

                ```kotlin
                fun saveEncryptedMessage(content: String, key: SecretKey): String {
                    val sealed = AesGcmCipher.encrypt(content, key)
                    return sealed // prefixed with enc:v1: + 12-byte IV + GCM tag
                }
                ```

                | Layer | Responsibility | Network Calls |
                | --- | --- | --- |
                | `:shared-core` | SQLite + AES-256-GCM + MCP | `0` |
                | `:shared-ui` | GlassTheme + MarkdownText | `0` |
                | `:desktop-cmp` | Managed `llama-server` + RAG | `0` |
            """.trimIndent(),
            tps = 48.6f,
            promptSpeed = 312f,
            contextTokens = 1420
        )
    )

    private fun renderSnapshot(
        fileName: String,
        state: DesktopUiState,
        settingsTab: SettingsTab = SettingsTab.APPEARANCE,
        modelTab: ModelManagerTab = ModelManagerTab.INSTALLED
    ) = runBlocking {
        SharedI18n.currentLanguage = state.language
        val scene = ImageComposeScene(
            width = 1360,
            height = 840,
            density = Density(1f),
            coroutineContext = coroutineContext
        ) {
            DesktopWorkspaceScaffold(
                state = state,
                onNewChat = {},
                onSelectConversation = {},
                onRenameConversation = { _, _ -> },
                onDeleteConversation = {},
                onSearchChange = {},
                onSendMessage = {},
                onDraftChange = {},
                onStopGeneration = {},
                onAttachFile = {},
                onRemoveAttachment = {},
                onRegenerate = {},
                onForkFrom = {},
                onSelectModel = {},
                onDownloadModel = {},
                onCancelDownload = {},
                onAddWatchedFolder = {},
                onUpdatePrefs = {},
                onToggleSidebar = {},
                onToggleInspector = {},
                onSelectInspectorTab = {},
                onSetSettingsModal = {},
                onSetCommandPalette = {},
                onDismissWizard = {},
                onResolveDiff = { _, _ -> },
                onToggleStdioMcp = {},
                onSetLocalApi = {},
                onSetLanP2p = {},
                initialSettingsTab = settingsTab,
                initialModelTab = modelTab
            )
        }
        try {
            val image = scene.render()
            val bytes = image.encodeToData(EncodedImageFormat.PNG)?.bytes
                ?: error("Failed to encode $fileName")
            val outDir = File("build/visual-snapshots").apply { mkdirs() }
            val outFile = File(outDir, fileName)
            outFile.writeBytes(bytes)
            assertTrue("$fileName must be written (>10KB), got ${bytes.size}", outFile.isFile && bytes.size > 10_000)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `renders all mandatory phase 4 plus upgraded model manager and settings snapshots`() {
        val catalog = HardwareDetector.curatedDesktopCatalog(sampleHw)
        val extraModels = listOf(
            DiscoveredLocalModel("OffconAI", File("/models/Qwen3.5-14B-Q4_K_M.gguf"), sampleModel, managedByOffcon = true),
            DiscoveredLocalModel(
                "LM Studio",
                File("/home/user/.lmstudio/models/gemma-4-E4B-it-Q4_K_M.gguf"),
                catalog[1].model.copy(localFilePath = "/home/user/.lmstudio/models/gemma-4-E4B-it-Q4_K_M.gguf", hasMmproj = true),
                managedByOffcon = false
            ),
            DiscoveredLocalModel(
                "Ollama",
                File("/home/user/.ollama/models/blobs/sha256-abc123"),
                catalog[0].model.copy(name = "qwen3.5:4b", localFilePath = "/home/user/.ollama/models/blobs/sha256-abc123"),
                managedByOffcon = false
            )
        )
        val baseState = DesktopUiState(
            prefs = DesktopPreferences(
                settings = GenerationSettings(darkModePreference = "dark", themeColorName = "offcon"),
                llamaServerBinaryPath = "/usr/local/bin/llama-server"
            ),
            language = SharedLanguage.KO,
            hardware = sampleHw,
            discoveredModels = extraModels,
            catalogModels = catalog,
            recommendedModels = catalog.take(3),
            activeModel = sampleModel,
            isModelLoaded = true,
            conversations = sampleConversations,
            activeConversationId = "c1",
            watchedFolders = listOf(WatchedFolderStatus("/home/user/offconai/docs", fileCount = 14, chunkCount = 92, watching = true))
        )

        // 1) Empty state (dark)
        renderSnapshot("01_empty_dark.png", baseState.copy(messages = emptyList()))

        // 2) Active chat with markdown, syntax highlighting, thinking card, and metrics (dark)
        renderSnapshot("02_chat_markdown_thinking_dark.png", baseState.copy(messages = sampleMessages))

        // 3) Active chat (light mode)
        renderSnapshot(
            "03_chat_light.png",
            baseState.copy(
                prefs = baseState.prefs.copy(settings = baseState.prefs.settings.copy(darkModePreference = "light")),
                messages = sampleMessages
            )
        )

        // 4) Inspector open (Tools & Inline Diff approval + RAG evidence ready)
        renderSnapshot(
            "04_inspector_open.png",
            baseState.copy(
                messages = sampleMessages,
                inspectorOpen = true,
                inspectorTab = InspectorTab.TOOLS_DIFF,
                ragEvidence = listOf(
                    RagEvidenceChunk("ARCHITECTURE.md", "/home/user/offconai/docs/ARCHITECTURE.md", "L12–L28", 0.91f, "OffconAI keeps prompts and conversations encrypted with AES-256-GCM.", true)
                ),
                pendingApprovals = listOf(
                    PendingDiffApproval(
                        id = "diff-1",
                        toolName = "write_patch",
                        targetPath = "AesGcmCipher.kt",
                        language = "kotlin",
                        commandPreview = "apply_patch AesGcmCipher.kt",
                        unifiedDiff = """
                            --- a/AesGcmCipher.kt
                            +++ b/AesGcmCipher.kt
                            @@ -18,3 +18,4 @@
                             fun encrypt(plaintext: String, key: SecretKey): String {
                            -    val iv = ByteArray(12)
                            +    val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
                                 return seal(iv, plaintext, key)
                             }
                        """.trimIndent()
                    )
                )
            )
        )

        // 5) First-run onboarding wizard
        renderSnapshot(
            "05_first_run_wizard.png",
            baseState.copy(showFirstRunWizard = true)
        )

        // 6) Dedicated Model Manager — Installed Models
        renderSnapshot(
            "06_model_manager_installed.png",
            baseState.copy(destination = DesktopDestination.MODELS),
            modelTab = ModelManagerTab.INSTALLED
        )

        // 7) Dedicated Model Manager — Catalog & Hugging Face Lookup
        renderSnapshot(
            "07_model_manager_catalog.png",
            baseState.copy(
                destination = DesktopDestination.MODELS,
                remoteLookupResults = listOf(
                    RemoteGgufEntry("unsloth/Qwen3.5-4B-GGUF", "Qwen3.5-4B-Q4_K_M.gguf", "https://huggingface.co/...", 2_680_000_000L, null, "Q4_K_M", false),
                    RemoteGgufEntry("unsloth/Qwen3.5-4B-GGUF", "Qwen3.5-4B-Q8_0.gguf", "https://huggingface.co/...", 4_350_000_000L, null, "Q8_0", false)
                )
            ),
            modelTab = ModelManagerTab.CATALOG
        )

        // 8) Redesigned Split-Pane Settings Dialog — Managed Engines (llama.cpp / PolyStrata / vLLM)
        renderSnapshot(
            "08_settings_dialog_dark.png",
            baseState.copy(
                messages = sampleMessages,
                showSettingsModal = true,
                prefs = baseState.prefs.copy(activeEngine = DesktopEngineKind.POLYSTRATA)
            ),
            settingsTab = SettingsTab.ENGINE
        )

        // 9) Settings Dialog — 5 API Endpoint Formats (Ollama / LM Studio / Native 3)
        renderSnapshot(
            "09_settings_api_endpoints.png",
            baseState.copy(
                messages = sampleMessages,
                showSettingsModal = true,
                prefs = baseState.prefs.copy(
                    connectionMode = EngineConnectionMode.EXTERNAL_ENDPOINT,
                    endpointFormat = ApiEndpointFormat.OLLAMA,
                    externalBaseUrl = ApiEndpointFormat.OLLAMA.defaultBaseUrl
                ),
                endpointProbe = EndpointProbeResult(
                    ok = true,
                    format = ApiEndpointFormat.OLLAMA,
                    baseUrl = "http://127.0.0.1:11434",
                    models = listOf("qwen3.5:4b", "gemma4:e4b", "deepseek-v4-flash"),
                    message = "Ollama · 3 models"
                )
            ),
            settingsTab = SettingsTab.ENGINE
        )

        // 10) Sea Glass Desktop Workspace (Light)
        renderSnapshot(
            "12_desktop_seaglass_light.png",
            baseState.copy(
                prefs = baseState.prefs.copy(
                    settings = baseState.prefs.settings.copy(
                        darkModePreference = "light",
                        themeColorName = "seaglass"
                    )
                ),
                messages = sampleMessages
            )
        )

        // 11) Sea Glass Desktop Workspace (Dark)
        renderSnapshot(
            "13_desktop_seaglass_dark.png",
            baseState.copy(
                prefs = baseState.prefs.copy(
                    settings = baseState.prefs.settings.copy(
                        darkModePreference = "dark",
                        themeColorName = "seaglass"
                    )
                ),
                messages = sampleMessages
            )
        )

        // 12 & 13) Pure CMP Sea Glass Design Sheet (Desktop 3-column Bento + Mobile 1-column)
        renderDesignSheetSnapshot("10_seaglass_design_sheet_light.png", width = 1400, height = 1040)
        renderDesignSheetSnapshot("11_seaglass_design_sheet_mobile.png", width = 440, height = 1200)
    }

    private fun renderDesignSheetSnapshot(
        fileName: String,
        width: Int,
        height: Int
    ) = runBlocking {
        val scene = ImageComposeScene(
            width = width,
            height = height,
            density = Density(1f),
            coroutineContext = coroutineContext
        ) {
            SeaGlassDesignSheetScreen(
                initialDark = false,
                animated = false
            )
        }
        try {
            val image = scene.render()
            val bytes = image.encodeToData(EncodedImageFormat.PNG)?.bytes
                ?: error("Failed to encode $fileName")
            val outDir = File("build/visual-snapshots").apply { mkdirs() }
            val outFile = File(outDir, fileName)
            outFile.writeBytes(bytes)
            assertTrue("$fileName must be written (>10KB), got ${bytes.size}", outFile.isFile && bytes.size > 10_000)
        } finally {
            scene.close()
        }
    }
}
