package com.localllm.desktop

import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.ReasoningEffortTier
import com.localllm.desktop.state.DesktopSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.crypto.spec.SecretKeySpec

class DesktopSettingsStoreTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun reasoningEffortSurvivesReopeningOldSettingsAndChangingTiers() {
        val testKey = SecretKeySpec(ByteArray(32), "AES")
        fun store() = DesktopSettingsStore(temp.root, testKey)
        temp.newFile("settings.json").writeText("""{"top_k":24}""")
        var previous = store().load()
        assertEquals(GenerationSettings().reasoningEffort, previous.settings.reasoningEffort)

        for (tier in ReasoningEffortTier.ordered) {
            store().save(previous.copy(settings = previous.settings.copy(reasoningEffort = tier.anchor)))
            previous = store().load()
            assertEquals(tier.anchor, previous.settings.reasoningEffort)
            assertEquals(24, previous.settings.topK)
        }
    }
}
