package com.localllm.android.engine

import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class HfCredentialTest {
    private fun credentials(url: String): String? = HfSource.withAuth(
        Request.Builder().url(url).header("Authorization", "old"), "token"
    ).build().header("Authorization")

    @Test fun checksTheParsedDestinationIncludingPortAndUserInfo() {
        assertEquals("Bearer token", credentials("https://huggingface.co:443/a"))
        assertNull(credentials("https://huggingface.co.example/a"))
        assertNull(credentials("https://cdn-lfs.huggingface.co/a"))
        assertNull(credentials("https://huggingface.co:8443/a"))
        assertNull(credentials("http://huggingface.co/a"))
        assertNull(credentials("https://hf-mirror.com/a"))
        assertThrows(IllegalArgumentException::class.java) { credentials("https://huggingface.co@mirror.example/a") }
        assertThrows(IllegalArgumentException::class.java) { credentials("https://user@huggingface.co/a") }
    }

    @Test fun mirrorRewriteCannotForwardCredentialsOrModifyQueriesOnOtherHosts() {
        val old = HfSource.useMirror
        try {
            HfSource.useMirror = true
            assertNull(credentials(HfSource.rewrite("https://huggingface.co/a")))
            val thirdParty = "https://mirror.example/redirect?to=https://huggingface.co"
            assertEquals(thirdParty, HfSource.rewrite(thirdParty))
        } finally {
            HfSource.useMirror = old
        }
    }
}
