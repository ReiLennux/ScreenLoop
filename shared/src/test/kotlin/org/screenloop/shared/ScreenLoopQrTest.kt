package org.screenloop.shared

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLoopQrTest {

    @Test
    fun `accepts canonical ScreenLoop QR payload shown on the TV`() {
        assertTrue(ScreenLoopProtocol.isScreenLoopQrContent("http://192.168.1.50:8765"))
    }

    @Test
    fun `accepts payload without scheme`() {
        assertTrue(ScreenLoopProtocol.isScreenLoopQrContent("192.168.1.50:8765"))
    }

    @Test
    fun `rejects QR codes that are not ScreenLoop endpoints`() {
        assertFalse(ScreenLoopProtocol.isScreenLoopQrContent(""))
        assertFalse(ScreenLoopProtocol.isScreenLoopQrContent("hello world"))
        assertFalse(ScreenLoopProtocol.isScreenLoopQrContent("https://example.com"))
        assertFalse(ScreenLoopProtocol.isScreenLoopQrContent("https://example.com:8765"))
        assertFalse(ScreenLoopProtocol.isScreenLoopQrContent("http://mi-tv.local:8765"))
        assertFalse(ScreenLoopProtocol.isScreenLoopQrContent("http://192.168.1.50:9000"))
    }
}
