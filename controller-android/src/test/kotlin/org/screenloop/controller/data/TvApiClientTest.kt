package org.screenloop.controller.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.screenloop.shared.PairResponse
import org.screenloop.shared.ScreenLoopJson
import org.screenloop.shared.ScreenLoopProtocol
import org.screenloop.shared.SideImageState
import org.screenloop.shared.SideImagesResponse
import org.screenloop.shared.UploadStatusResponse
import org.screenloop.shared.VideoItem
import java.io.ByteArrayInputStream
import java.security.MessageDigest

class TvApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: TvApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = TvApiClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `pair sends pin and parses token`() = runBlocking {
        val expected = PairResponse(token = "abc123token", deviceId = "tv-1", deviceName = "TV Entrada")
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(ScreenLoopJson.instance.encodeToString(PairResponse.serializer(), expected)),
        )

        val result = client.pair(server.hostName, server.port, "123456", "Pixel")
        assertEquals(expected, result)

        val recorded = server.takeRequest()
        assertEquals("/api/pair", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("123456"))
    }

    @Test
    fun `chunked upload resumes from server offset and sends sha256 on final chunk`() = runBlocking {
        val payload = ByteArray(1024) { 7 }
        val sha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
        val screen = SavedScreen("tv-1", "TV", server.hostName, server.port, "tok-xyz")

        // 1. Status reports 256 bytes already on TV
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                ScreenLoopJson.instance.encodeToString(
                    UploadStatusResponse.serializer(),
                    UploadStatusResponse("vid1", 256L, 1024L, completed = false),
                ),
            ),
        )
        // 2. Final PUT receives remaining 768 bytes
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                ScreenLoopJson.instance.encodeToString(
                    UploadStatusResponse.serializer(),
                    UploadStatusResponse(
                        videoId = "vid1",
                        receivedBytes = 1024L,
                        totalBytes = 1024L,
                        completed = true,
                        sha256Verified = true,
                        video = VideoItem("vid1", "vid1.mp4", "Demo", 1024L, 5000L, sha, 1L),
                    ),
                ),
            ),
        )

        val fileName = "✨HW68 mini✨ | SMARTWATCH [961591195168314].mp4"
        val title = "✨ Promo ✨"
        val status = client.uploadVideoChunked(
            screen = screen,
            videoId = "vid1",
            fileName = fileName,
            title = title,
            totalSize = payload.size.toLong(),
            sha256 = sha,
            openStreamAtOffset = { off ->
                ByteArrayInputStream(payload, off.toInt(), payload.size - off.toInt())
            },
            onProgress = { _, _ -> },
        )

        assertTrue(status.completed)
        server.takeRequest() // status
        val putReq = server.takeRequest()
        assertEquals("256", putReq.getHeader(ScreenLoopProtocol.HEADER_UPLOAD_OFFSET))
        assertEquals(sha, putReq.getHeader(ScreenLoopProtocol.HEADER_FILE_SHA256))
        assertEquals(ScreenLoopProtocol.encodeHeaderValue(fileName), putReq.getHeader(ScreenLoopProtocol.HEADER_FILE_NAME))
        assertEquals(ScreenLoopProtocol.encodeHeaderValue(title), putReq.getHeader(ScreenLoopProtocol.HEADER_VIDEO_TITLE))
        assertEquals(768L, putReq.bodySize)
    }

    @Test
    fun `side image upload sends bytes to slot and parses response`() = runBlocking {
        val screen = SavedScreen("tv-1", "TV", server.hostName, server.port, "tok-xyz")
        val expected = SideImagesResponse(
            left = SideImageState(configured = true, sizeBytes = 3L),
            right = SideImageState(),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                ScreenLoopJson.instance.encodeToString(SideImagesResponse.serializer(), expected),
            ),
        )

        val payload = byteArrayOf(1, 2, 3)
        val result = client.uploadSideImage(
            screen = screen,
            slot = ScreenLoopProtocol.SIDE_IMAGE_SLOT_LEFT,
            bytes = payload,
        )

        assertEquals(expected, result)
        val putReq = server.takeRequest()
        assertEquals("/api/side-images/${ScreenLoopProtocol.SIDE_IMAGE_SLOT_LEFT}", putReq.path)
        assertEquals("PUT", putReq.method)
        assertEquals("Bearer tok-xyz", putReq.getHeader("Authorization"))
        assertEquals(3L, putReq.bodySize)
    }

    @Test
    fun `side image delete clears slot`() = runBlocking {
        val screen = SavedScreen("tv-1", "TV", server.hostName, server.port, "tok-xyz")
        val expected = SideImagesResponse(right = SideImageState(configured = true, sizeBytes = 5L))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                ScreenLoopJson.instance.encodeToString(SideImagesResponse.serializer(), expected),
            ),
        )

        val result = client.deleteSideImage(screen, ScreenLoopProtocol.SIDE_IMAGE_SLOT_LEFT)

        assertEquals(expected, result)
        val deleteReq = server.takeRequest()
        assertEquals("/api/side-images/${ScreenLoopProtocol.SIDE_IMAGE_SLOT_LEFT}", deleteReq.path)
        assertEquals("DELETE", deleteReq.method)
    }
}
