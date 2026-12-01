package com.localllm.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * Verifies the shipped network security configuration disables global cleartext
 * traffic and allows plain HTTP only for explicit loopback/emulator hosts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NetworkSecurityConfigTest {

    @Test
    fun `base config forbids cleartext and domain config allows only loopback hosts`() {
        val parser = RuntimeEnvironment.getApplication().resources.getXml(R.xml.network_security_config)
        var baseCleartext: Boolean? = null
        val allowedCleartextDomains = mutableSetOf<String>()
        var inCleartextDomainConfig = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "base-config" -> {
                        baseCleartext = parser.getAttributeBooleanValue(null, "cleartextTrafficPermitted", true)
                    }
                    "domain-config" -> {
                        inCleartextDomainConfig =
                            parser.getAttributeBooleanValue(null, "cleartextTrafficPermitted", false)
                    }
                    "domain" -> if (inCleartextDomainConfig) {
                        allowedCleartextDomains += parser.nextText().trim()
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "domain-config") {
                    inCleartextDomainConfig = false
                }
            }
            event = parser.next()
        }
        parser.close()

        assertEquals("base-config must explicitly disable cleartext", false, baseCleartext)
        assertTrue(allowedCleartextDomains.containsAll(setOf("localhost", "127.0.0.1", "::1", "10.0.2.2")))
        assertFalse(allowedCleartextDomains.any { it.contains("*") || it.contains("/") })
    }
}
