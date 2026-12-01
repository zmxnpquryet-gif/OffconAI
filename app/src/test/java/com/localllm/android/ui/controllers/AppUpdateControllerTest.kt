package com.localllm.android.ui.controllers

import android.content.Context
import com.localllm.android.R
import com.localllm.android.data.preferences.AppSettingsStore
import com.localllm.android.model.GenerationSettings
import com.localllm.android.update.AppUpdateInfo
import com.localllm.android.update.UpdateCheckResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateControllerTest {

    private lateinit var settingsStore: AppSettingsStore
    private lateinit var updatePrefs: android.content.SharedPreferences

    private val sampleUpdate = AppUpdateInfo(
        latestVersion = "v2.4.0",
        releaseUrl = "https://github.com/zmxnpquryet-gif/OffconAI/releases/tag/v2.4.0"
    )

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        val settingsPrefs = app.getSharedPreferences("test_update_settings", Context.MODE_PRIVATE)
        settingsPrefs.edit().clear().commit()
        settingsStore = AppSettingsStore(settingsPrefs)

        updatePrefs = app.getSharedPreferences("test_app_updates", Context.MODE_PRIVATE)
        updatePrefs.edit().clear().commit()
    }

    private fun resolveString(resId: Int, args: Array<out Any>): String =
        RuntimeEnvironment.getApplication().getString(resId, *args)

    @Test
    fun `settings store defaults autoCheckUpdates to false and persists toggle and timestamp`() {
        assertFalse(settingsStore.loadSettings().autoCheckUpdates)
        assertEquals(0L, settingsStore.getLastUpdateCheckMs())

        val initial = settingsStore.loadSettings()
        val enabled = initial.copy(autoCheckUpdates = true)
        settingsStore.saveSettings(enabled, initial)
        assertTrue(settingsStore.loadSettings().autoCheckUpdates)

        settingsStore.setLastUpdateCheckMs(1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, settingsStore.getLastUpdateCheckMs())

        val disabled = enabled.copy(autoCheckUpdates = false)
        settingsStore.saveSettings(disabled, enabled)
        assertFalse(settingsStore.loadSettings().autoCheckUpdates)
    }

    @Test
    fun `startup check makes zero network calls when autoCheckUpdates is false`() = runTest {
        val calls = AtomicInteger(0)
        val controller = AppUpdateController(
            scope = this,
            settingsStore = settingsStore,
            updatePrefs = updatePrefs,
            currentSettings = { GenerationSettings(autoCheckUpdates = false) },
            resolveString = ::resolveString,
            checkRelease = {
                calls.incrementAndGet()
                UpdateCheckResult.Available(sampleUpdate)
            },
            nowMs = { 1_000_000L },
            currentVersion = "2.3.2"
        )

        controller.checkForUpdate(force = false)
        advanceUntilIdle()

        assertEquals(0, calls.get())
        assertNull(controller.appUpdate.value)
        assertEquals(0L, settingsStore.getLastUpdateCheckMs())
    }

    @Test
    fun `startup check enforces 24 hour cooldown when autoCheckUpdates is true`() = runTest {
        val calls = AtomicInteger(0)
        var clock = 1_700_000_000_000L
        val controller = AppUpdateController(
            scope = this,
            settingsStore = settingsStore,
            updatePrefs = updatePrefs,
            currentSettings = { GenerationSettings(autoCheckUpdates = true) },
            resolveString = ::resolveString,
            checkRelease = {
                calls.incrementAndGet()
                UpdateCheckResult.Available(sampleUpdate)
            },
            nowMs = { clock },
            currentVersion = "2.3.2"
        )

        // First startup: runs and records timestamp.
        controller.checkForUpdate(force = false)
        advanceUntilIdle()
        assertEquals(1, calls.get())
        assertEquals(sampleUpdate, controller.appUpdate.value)
        assertEquals(clock, settingsStore.getLastUpdateCheckMs())

        // Within 24h cooldown: must NOT call checker again.
        clock += AppUpdateController.COOLDOWN_MS - 1_000L
        controller.checkForUpdate(force = false)
        advanceUntilIdle()
        assertEquals(1, calls.get())

        // At/after 24h cooldown: runs again.
        clock += 1_000L
        controller.checkForUpdate(force = false)
        advanceUntilIdle()
        assertEquals(2, calls.get())
        assertEquals(clock, settingsStore.getLastUpdateCheckMs())
    }

    @Test
    fun `force check bypasses autoCheckUpdates off and cooldown`() = runTest {
        val calls = AtomicInteger(0)
        val clock = 1_700_000_000_000L
        settingsStore.setLastUpdateCheckMs(clock - 1_000L)

        val controller = AppUpdateController(
            scope = this,
            settingsStore = settingsStore,
            updatePrefs = updatePrefs,
            currentSettings = { GenerationSettings(autoCheckUpdates = false) },
            resolveString = ::resolveString,
            checkRelease = {
                calls.incrementAndGet()
                UpdateCheckResult.Available(sampleUpdate)
            },
            nowMs = { clock },
            currentVersion = "2.3.2"
        )

        controller.checkForUpdate(force = true)
        advanceUntilIdle()

        assertEquals(1, calls.get())
        assertEquals(sampleUpdate, controller.appUpdate.value)
        assertEquals(clock, settingsStore.getLastUpdateCheckMs())
        assertTrue(controller.statusMessage.value.orEmpty().contains(sampleUpdate.latestVersion))
    }

    @Test
    fun `turning autoCheckUpdates off clears banner immediately and turning on checks immediately`() = runTest {
        val calls = AtomicInteger(0)
        var settings = GenerationSettings(autoCheckUpdates = true)
        var clock = 1_700_000_000_000L

        val controller = AppUpdateController(
            scope = this,
            settingsStore = settingsStore,
            updatePrefs = updatePrefs,
            currentSettings = { settings },
            resolveString = ::resolveString,
            checkRelease = {
                calls.incrementAndGet()
                UpdateCheckResult.Available(sampleUpdate)
            },
            nowMs = { clock },
            currentVersion = "2.3.2"
        )

        controller.checkForUpdate(force = false)
        advanceUntilIdle()
        assertNotNull(controller.appUpdate.value)
        assertEquals(1, calls.get())

        // Toggling OFF clears the banner immediately without calling network.
        settings = settings.copy(autoCheckUpdates = false)
        controller.onAutoCheckChanged(false)
        assertNull(controller.appUpdate.value)
        assertNull(controller.statusMessage.value)
        assertEquals(1, calls.get())

        // Toggling back ON within cooldown forces an immediate check.
        clock += 5_000L
        settings = settings.copy(autoCheckUpdates = true)
        controller.onAutoCheckChanged(true)
        advanceUntilIdle()
        assertEquals(2, calls.get())
        assertEquals(sampleUpdate, controller.appUpdate.value)
    }

    @Test
    fun `dismissed release stays hidden on auto check but surfaces on manual force check`() = runTest {
        var clock = 1_700_000_000_000L
        val controller = AppUpdateController(
            scope = this,
            settingsStore = settingsStore,
            updatePrefs = updatePrefs,
            currentSettings = { GenerationSettings(autoCheckUpdates = true) },
            resolveString = ::resolveString,
            checkRelease = { UpdateCheckResult.Available(sampleUpdate) },
            nowMs = { clock },
            currentVersion = "2.3.2"
        )

        controller.checkForUpdate(force = false)
        advanceUntilIdle()
        assertEquals(sampleUpdate, controller.appUpdate.value)

        controller.dismissAppUpdate()
        assertNull(controller.appUpdate.value)

        // After 24h automatic check, dismissed version remains suppressed.
        clock += AppUpdateController.COOLDOWN_MS
        controller.checkForUpdate(force = false)
        advanceUntilIdle()
        assertNull(controller.appUpdate.value)

        // Explicit manual check surfaces the update.
        controller.checkForUpdate(force = true)
        advanceUntilIdle()
        assertEquals(sampleUpdate, controller.appUpdate.value)
    }

    @Test
    fun `manual check reports up to date and failure status honestly`() = runTest {
        var nextResult: UpdateCheckResult = UpdateCheckResult.UpToDate
        val controller = AppUpdateController(
            scope = this,
            settingsStore = settingsStore,
            updatePrefs = updatePrefs,
            currentSettings = { GenerationSettings(autoCheckUpdates = false) },
            resolveString = ::resolveString,
            checkRelease = { nextResult },
            nowMs = { 1_700_000_000_000L },
            currentVersion = "2.3.2"
        )

        controller.checkForUpdate(force = true)
        advanceUntilIdle()
        assertNull(controller.appUpdate.value)
        assertEquals(
            RuntimeEnvironment.getApplication().getString(R.string.settings_check_updates_up_to_date, "2.3.2"),
            controller.statusMessage.value
        )

        nextResult = UpdateCheckResult.Failed
        controller.checkForUpdate(force = true)
        advanceUntilIdle()
        assertEquals(
            RuntimeEnvironment.getApplication().getString(R.string.settings_check_updates_failed),
            controller.statusMessage.value
        )
    }
}
