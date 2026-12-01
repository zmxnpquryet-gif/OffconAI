package com.localllm.android.ui.controllers

import android.content.SharedPreferences
import com.localllm.android.BuildConfig
import com.localllm.android.R
import com.localllm.android.data.preferences.AppSettingsStore
import com.localllm.android.model.GenerationSettings
import com.localllm.android.update.AppUpdateInfo
import com.localllm.android.update.UpdateCheckResult
import com.localllm.android.update.UpdateChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates opt-in GitHub release update checks with a 24-hour startup cooldown.
 *
 * Offline-first invariant: when [GenerationSettings.autoCheckUpdates] is `false`,
 * [checkForUpdate] with `force = false` returns immediately without instantiating
 * [UpdateChecker] or touching the network.
 */
internal class AppUpdateController(
    private val scope: CoroutineScope,
    private val settingsStore: AppSettingsStore,
    private val updatePrefs: SharedPreferences,
    private val currentSettings: () -> GenerationSettings,
    private val resolveString: (resId: Int, args: Array<out Any>) -> String,
    private val checkRelease: suspend () -> UpdateCheckResult = { UpdateChecker().checkLatestRelease() },
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val currentVersion: String = BuildConfig.VERSION_NAME
) {
    private val _appUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val appUpdate: StateFlow<AppUpdateInfo?> = _appUpdate.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var activeCheckJob: Job? = null

    fun checkForUpdate(force: Boolean = false) {
        val now = nowMs()
        if (!force) {
            if (!currentSettings().autoCheckUpdates) return
            val lastCheck = settingsStore.getLastUpdateCheckMs()
            if (lastCheck > 0L && now >= lastCheck && (now - lastCheck) < COOLDOWN_MS) {
                return
            }
        }

        activeCheckJob?.cancel()
        activeCheckJob = scope.launch {
            _isChecking.value = true
            if (force) {
                _statusMessage.value = str(R.string.settings_check_updates_checking)
            }
            try {
                settingsStore.setLastUpdateCheckMs(now)
                val result = try {
                    checkRelease()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    UpdateCheckResult.Failed
                }

                if (!force && !currentSettings().autoCheckUpdates) {
                    _appUpdate.value = null
                    return@launch
                }

                when (result) {
                    is UpdateCheckResult.Available -> {
                        val dismissed = updatePrefs.getString(DISMISSED_UPDATE_KEY, null)
                        if (force || result.info.latestVersion != dismissed) {
                            _appUpdate.value = result.info
                        }
                        if (force) {
                            _statusMessage.value = str(
                                R.string.settings_check_updates_available,
                                result.info.latestVersion
                            )
                        }
                    }
                    UpdateCheckResult.UpToDate -> {
                        _appUpdate.value = null
                        if (force) {
                            _statusMessage.value = str(
                                R.string.settings_check_updates_up_to_date,
                                currentVersion
                            )
                        }
                    }
                    UpdateCheckResult.Failed -> {
                        if (force) {
                            _statusMessage.value = str(R.string.settings_check_updates_failed)
                        }
                    }
                }
            } finally {
                _isChecking.value = false
            }
        }
    }

    fun onAutoCheckChanged(enabled: Boolean) {
        if (!enabled) {
            activeCheckJob?.cancel()
            activeCheckJob = null
            _isChecking.value = false
            _appUpdate.value = null
            _statusMessage.value = null
        } else {
            checkForUpdate(force = true)
        }
    }

    fun dismissAppUpdate() {
        _appUpdate.value?.let { update ->
            updatePrefs.edit().putString(DISMISSED_UPDATE_KEY, update.latestVersion).apply()
        }
        _appUpdate.value = null
    }

    private fun str(resId: Int, vararg args: Any): String = resolveString(resId, args)

    companion object {
        const val COOLDOWN_MS: Long = 24L * 60L * 60L * 1000L
        const val DISMISSED_UPDATE_KEY: String = "dismissed_update_version"
    }
}
