package com.localllm.android.data.preferences

import android.app.Application
import android.content.Context
import com.localllm.android.model.GenerationSettings
import com.localllm.android.model.ReasoningEffortTier
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppSettingsStoreTest {
    @Test
    fun reasoningEffortSurvivesReopeningOldPreferencesAndChangingTiers() {
        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("effort-test", Context.MODE_PRIVATE)
        prefs.edit().putInt("top_k", 24).apply()
        var previous = AppSettingsStore(prefs).loadSettings()
        assertEquals(GenerationSettings().reasoningEffort, previous.reasoningEffort)

        for (tier in ReasoningEffortTier.ordered) {
            AppSettingsStore(prefs).saveSettings(previous.copy(reasoningEffort = tier.anchor), previous)
            previous = AppSettingsStore(prefs).loadSettings()
            assertEquals(tier.anchor, previous.reasoningEffort)
            assertEquals(24, previous.topK)
        }
    }
}
