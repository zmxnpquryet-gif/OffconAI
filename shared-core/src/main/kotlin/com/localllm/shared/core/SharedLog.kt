package com.localllm.shared.core

/**
 * Lightweight platform-neutral logger for `:shared-core`.
 * Android can attach `android.util.Log` on startup; desktop defaults to quiet stderr for warnings/errors.
 */
object SharedLog {
    @Volatile
    var delegate: ((level: Level, tag: String, message: String, error: Throwable?) -> Unit)? = null

    enum class Level { DEBUG, INFO, WARN, ERROR }

    fun d(tag: String, message: String) = log(Level.DEBUG, tag, message, null)
    fun i(tag: String, message: String) = log(Level.INFO, tag, message, null)
    fun w(tag: String, message: String, error: Throwable? = null) = log(Level.WARN, tag, message, error)
    fun e(tag: String, message: String, error: Throwable? = null) = log(Level.ERROR, tag, message, error)

    private fun log(level: Level, tag: String, message: String, error: Throwable?) {
        val custom = delegate
        if (custom != null) {
            custom(level, tag, message, error)
            return
        }
        if (level == Level.WARN || level == Level.ERROR) {
            System.err.println("[$level/$tag] $message" + (error?.let { " (${it.message})" } ?: ""))
        }
    }
}
