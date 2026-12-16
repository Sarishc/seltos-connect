package com.sarish.seltosconnect.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The test-build AI address may only point at this device, so the API key can't be sent elsewhere. */
class LocalAddressTest {
    @Test fun acceptsThisDevice() {
        assertTrue(GeminiClient.isLocalAddress("http://127.0.0.1:8765"))
        assertTrue(GeminiClient.isLocalAddress("http://localhost:8765/"))
        assertTrue(GeminiClient.isLocalAddress("http://10.0.2.2:8765"))
    }

    @Test fun rejectsAnythingElse() {
        assertFalse(GeminiClient.isLocalAddress("https://attacker.com"))
        assertFalse(GeminiClient.isLocalAddress("http://127.0.0.1.attacker.com"))
        assertFalse(GeminiClient.isLocalAddress("http://attacker.com/127.0.0.1"))
        assertFalse(GeminiClient.isLocalAddress("http://user@attacker.com"))
        assertFalse(GeminiClient.isLocalAddress("ftp://127.0.0.1"))
        assertFalse(GeminiClient.isLocalAddress(""))
        assertFalse(GeminiClient.isLocalAddress("not a url"))
    }
}
