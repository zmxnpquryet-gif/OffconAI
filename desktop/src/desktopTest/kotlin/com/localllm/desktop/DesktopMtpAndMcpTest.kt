package com.localllm.desktop

import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.LlmModel
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.model.PromptTemplateType
import com.localllm.desktop.engine.DesktopEngineKind
import com.localllm.desktop.engine.EngineLaunchSupport
import com.localllm.desktop.hardware.HardwareProfile
import com.localllm.desktop.hardware.LocalModelScanner
import com.localllm.desktop.state.DesktopPreferences
import com.localllm.desktop.state.DesktopSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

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

    private fun ggufStub(): ByteArray =
        byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()) + ByteArray(1_100_000)
}
