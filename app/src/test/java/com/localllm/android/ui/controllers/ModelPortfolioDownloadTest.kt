package com.localllm.android.ui.controllers

import android.app.Application
import com.localllm.android.data.ModelStorageManager
import com.localllm.android.data.preferences.AppSettingsStore
import com.localllm.android.engine.LlmEngine
import com.localllm.android.i18n.LocalizedStringProvider
import com.localllm.android.model.GenerationSettings
import com.localllm.android.service.ModelDownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ModelPortfolioDownloadTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun controller(scope: CoroutineScope) = ModelPortfolioController(
        app, scope, ModelStorageManager(app), AppSettingsStore(app), LlmEngine(app), null,
        LocalizedStringProvider(app) { "en" }, { GenerationSettings() }, {}, {}, {}, {}, {}
    )

    @Test
    fun `notification cancellation clears the busy model before the first progress event`() {
        val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        val service = Robolectric.buildService(ModelDownloadService::class.java).create()
        try {
            val controller = controller(scope)
            controller.restoreInitialModel()
            val modelId = controller.models.value.first().id
            controller.downloadModel(modelId)
            assertTrue(controller.models.value.first().isDownloading)
            // Exercise the initial foreground notification without running a network transfer.
            service.get().onStartCommand(null, 0, 1)
            val notification = shadowOf(service.get()).lastForegroundNotification
            val cancel = shadowOf(notification.actions.single().actionIntent).savedIntent
            service.get().onStartCommand(cancel, 0, 2)
            assertTrue(controller.models.value.none { it.isDownloading })
        } finally {
            service.destroy()
            scope.cancel()
        }
    }

    @Test
    fun `immediate retry ignores the delayed cancel and stays cancellable before progress`() {
        val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        val service = Robolectric.buildService(ModelDownloadService::class.java).create()
        try {
            val controller = controller(scope)
            controller.restoreInitialModel()
            val modelId = controller.models.value.first().id
            val application = shadowOf(app)
            controller.downloadModel(modelId)
            assertEquals(modelId, controller.activeDownloadStatus.value?.modelId)
            application.nextStartedService
            controller.cancelDownload(modelId)
            val previousCancel = application.nextStartedService
            controller.downloadModel(modelId)
            service.get().onStartCommand(previousCancel, 0, 1)
            assertEquals(modelId, ModelDownloadService.activeDownloadingModel?.id)
            assertEquals(modelId, controller.activeDownloadStatus.value?.modelId)

            service.get().onStartCommand(null, 0, 2)
            val notification = shadowOf(service.get()).lastForegroundNotification
            val cancel = shadowOf(notification.actions.single().actionIntent).savedIntent
            service.get().onStartCommand(cancel, 0, 3)
            assertTrue(controller.models.value.none { it.isDownloading })
            assertEquals(null, controller.activeDownloadStatus.value)
        } finally {
            service.destroy()
            scope.cancel()
        }
    }

    @Test
    fun `switching downloads leaves only the new model active and ignores an older cancel`() = runBlocking {
        val controller = controller(this)
        val (first, second) = controller.models.value
        controller.downloadModel(first.id)
        controller.downloadModel(second.id)
        assertEquals(listOf(second.id), controller.models.value.filter { it.isDownloading }.map { it.id })
        val application = shadowOf(app)
        application.nextStartedService
        application.nextStartedService
        controller.cancelDownload(first.id)
        assertEquals(null, application.nextStartedService)
        controller.cancelDownload(second.id)
        assertTrue(controller.models.value.none { it.isDownloading })
        assertEquals(second.id, application.nextStartedService.getStringExtra(ModelDownloadService.EXTRA_MODEL_ID))
    }
}
