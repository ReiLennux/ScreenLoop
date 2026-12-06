package org.screenloop.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiModelsTest {

    @Test
    fun `playlist document round-trips via kotlinx serialization`() {
        val original = PlaylistDocument(
            version = 12L,
            items = listOf(
                PlaylistItem(id = "a1b2", file = "promo-verano.mp4", title = "Promo verano", enabled = true),
                PlaylistItem(id = "c3d4", file = "menu.mp4", title = "Menú", enabled = false),
            ),
        )

        val encoded = ScreenLoopJson.instance.encodeToString(PlaylistDocument.serializer(), original)
        val decoded = ScreenLoopJson.instance.decodeFromString(PlaylistDocument.serializer(), encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun `endpoint parser handles full url, host port, and bare ip`() {
        assertEquals(
            EndpointAddress("192.168.1.42", 8765),
            ScreenLoopProtocol.parseEndpoint("http://192.168.1.42:8765"),
        )
        assertEquals(
            EndpointAddress("192.168.1.42", 9000),
            ScreenLoopProtocol.parseEndpoint("192.168.1.42:9000"),
        )
        assertEquals(
            EndpointAddress("10.0.0.5", ScreenLoopProtocol.DEFAULT_PORT),
            ScreenLoopProtocol.parseEndpoint("10.0.0.5"),
        )
        assertNull(ScreenLoopProtocol.parseEndpoint("   "))
    }
}
