package com.localllm.shared.core

import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/**
 * Shared-core module contract anchor verifying JVM + BundledSQLiteDriver availability
 * across Android and Compose Multiplatform Desktop targets.
 */
object SharedCoreRuntime {
    const val MODULE_NAME: String = "shared-core"

    fun openInMemorySqliteVersion(): String {
        val driver = BundledSQLiteDriver()
        driver.open(":memory:").use { conn ->
            conn.prepare("SELECT sqlite_version()").use { stmt ->
                check(stmt.step()) { "Failed to query SQLite version" }
                return stmt.getText(0)
            }
        }
    }
}
