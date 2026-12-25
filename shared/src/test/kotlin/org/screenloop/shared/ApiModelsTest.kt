package org.screenloop.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun `header values round-trip emoji, accents, spaces, brackets, and percent`() {
        val name = "✨HW68 mini✨ | SMARTWATCH | ELETRÔNICOS - NATAL-RN [961591195168314].mp4"
        val encoded = ScreenLoopProtocol.encodeHeaderValue(name)

        assertTrue(encoded.all { it.code in 0x20..0x7E })
        assertFalse(encoded.contains('✨'))
        assertEquals(name, ScreenLoopProtocol.decodeHeaderValue(encoded))
        assertEquals("100%.mp4", ScreenLoopProtocol.decodeHeaderValue("100%.mp4"))
        assertEquals("Menú ñ", ScreenLoopProtocol.decodeHeaderValue("Menú ñ"))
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

    @Test
    fun `endpoint parser ignores whitespace inside pasted addresses`() {
        assertEquals(
            EndpointAddress("100.248.90.85", 8765),
            ScreenLoopProtocol.parseEndpoint("http://100. 248.90.85:8765"),
        )
        assertEquals(
            EndpointAddress("192.168.1.50", 8765),
            ScreenLoopProtocol.parseEndpoint("  http://192.168.1.50:8765  "),
        )
    }

    @Test
    fun `udp discovery probe and announcement round-trip`() {
        val probe = ScreenLoopProtocol.encodeDiscoveryProbe()
        assertTrue(ScreenLoopProtocol.isDiscoveryProbe(probe))
        assertFalse(ScreenLoopProtocol.isDiscoveryProbe("otro".toByteArray()))

        val payload = ScreenLoopProtocol.encodeDiscoveryAnnouncement("TV Sala", 8765)
        assertEquals(
            DiscoveryAnnouncement("TV Sala", 8765),
            ScreenLoopProtocol.decodeDiscoveryAnnouncement(payload),
        )
        assertNull(ScreenLoopProtocol.decodeDiscoveryAnnouncement("no-json".toByteArray()))
    }

    @Test
    fun `side images response defaults and round-trips`() {
        val empty = ScreenLoopJson.instance.decodeFromString(
            SideImagesResponse.serializer(),
            "{}",
        )
        assertEquals(false, empty.left.configured)
        assertEquals(0L, empty.right.sizeBytes)

        val original = SideImagesResponse(
            left = SideImageState(configured = true, sizeBytes = 1234L),
            right = SideImageState(),
        )
        val encoded = ScreenLoopJson.instance.encodeToString(SideImagesResponse.serializer(), original)
        assertEquals(
            original,
            ScreenLoopJson.instance.decodeFromString(SideImagesResponse.serializer(), encoded),
        )
    }
}
