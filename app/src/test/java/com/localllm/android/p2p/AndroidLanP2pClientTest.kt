package com.localllm.android.p2p

import com.localllm.shared.core.crypto.AesGcmCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class AndroidLanP2pClientTest {

    @Test
    fun `parses valid offcon pair qr uri and rejects malformed inputs`() {
        val key = AesGcmCipher.generateKey()
        val keyB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(key.encoded)
        val uri = "offcon://pair?host=192.168.1.42&port=44123&pin=839201&key=$keyB64"

        val parsed = AndroidLanP2pClient.parsePairingUri(uri)
        assertNotNull(parsed)
        assertEquals("192.168.1.42", parsed!!.host)
        assertEquals(44123, parsed.port)
        assertEquals("839201", parsed.pin)
        assertEquals(keyB64, parsed.keyBase64)

        assertNull(AndroidLanP2pClient.parsePairingUri("https://example.com"))
        assertNull(AndroidLanP2pClient.parsePairingUri("offcon://pair?host=192.168.1.42&port=99999&pin=123456&key=$keyB64"))
        assertNull(AndroidLanP2pClient.parsePairingUri("offcon://pair?host=192.168.1.42&port=11434&pin=abc&key=$keyB64"))
        assertNull(AndroidLanP2pClient.parsePairingUri("offcon://pair?host=192.168.1.42&port=11434&pin=123456&key=short"))
    }
}
