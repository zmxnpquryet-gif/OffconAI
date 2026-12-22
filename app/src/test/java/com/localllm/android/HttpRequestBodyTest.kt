package com.localllm.android

import com.localllm.android.server.OllamaApiServer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRequestBodyTest {
    @Test
    fun allowsOnlyExactLoopbackOrigins() {
        assertTrue(OllamaApiServer.isAllowedCorsOrigin("http://localhost:3000"))
        assertTrue(OllamaApiServer.isAllowedCorsOrigin("http://127.0.0.1:8080"))
        assertTrue(OllamaApiServer.isAllowedCorsOrigin("https://localhost"))
        assertTrue(OllamaApiServer.isAllowedCorsOrigin("http://localhost"))

        // Prefix-spoofing and non-loopback origins must be rejected.
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("http://localhost.evil.example"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("http://localhost:80.evil.example"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("http://127.0.0.1.evil.example"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("http://127.0.0.1a:8080"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("https://example.com"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("http://user@localhost"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("ftp://localhost/file"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("null"))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin(""))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin(null))
        assertFalse(OllamaApiServer.isAllowedCorsOrigin("not a url"))
    }
}
