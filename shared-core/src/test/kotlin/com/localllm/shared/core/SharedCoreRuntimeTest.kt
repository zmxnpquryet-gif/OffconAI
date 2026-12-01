package com.localllm.shared.core

import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCoreRuntimeTest {
    @Test
    fun `bundled sqlite driver opens in-memory database and reports version`() {
        val version = SharedCoreRuntime.openInMemorySqliteVersion()
        assertTrue("Expected non-blank SQLite version, got '$version'", version.isNotBlank())
        assertTrue("Expected SQLite 3.x, got '$version'", version.startsWith("3."))
    }
}
