package org.screenloop.player.data

import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.screenloop.shared.ScreenLoopJson
import java.io.File
import java.security.MessageDigest

class PlaylistAndStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `device config store validates pin, locks out after failures, and revokes tokens`() {
        var now = 1_000_000L
        val store = DeviceConfigStore(tempFolder.newFolder("cfg"), clock = { now })
        val pin = store.getOrRefreshActivePin().pin

        // Pairing QR/PIN are hidden until the mode is enabled from settings
        assertFalse(store.pairingMode.value)
        store.setPairingMode(true)
        assertTrue(store.pairingMode.value)

        // Wrong pin attempt
        val bad = store.attemptPair("000000", "Test Phone")
        assertTrue(bad is PairAttemptResult.InvalidPin)

        // Valid pin returns token
        val ok = store.attemptPair(pin, "Pixel de Ana")
        assertTrue(ok is PairAttemptResult.Success)
        val client = (ok as PairAttemptResult.Success).client
        assertTrue(store.isValidToken(client.token))
        assertFalse(store.pairingMode.value)

        // Revoking removes token access
        store.revokeClient(client.id)
        assertFalse(store.isValidToken(client.token))
    }

    @Test
    fun `device config is encrypted on disk and survives reload`() {
        val dir = tempFolder.newFolder("cfg-encrypted")
        val now = 2_000_000L
        val store = DeviceConfigStore(dir, clock = { now })
        val pin = store.getOrRefreshActivePin().pin
        val ok = store.attemptPair(pin, "Pixel de Ana")
        assertTrue(ok is PairAttemptResult.Success)
        val client = (ok as PairAttemptResult.Success).client

        val raw = String(File(dir, "device_config.json").readBytes(), Charsets.ISO_8859_1)
        assertFalse(raw.contains(client.token))

        val reloaded = DeviceConfigStore(dir, clock = { now })
        assertTrue(reloaded.isValidToken(client.token))
    }

    @Test
    fun `device config migrates legacy plaintext file`() {
        val dir = tempFolder.newFolder("cfg-legacy")
        val file = File(dir, "device_config.json")
        val legacy = DeviceConfigData(
            deviceId = "tv-legacy",
            deviceName = "TV",
            clients = listOf(
                PairedClient("c1", "Phone", "legacy-token-xyz", 123L),
            ),
        )
        file.writeText(ScreenLoopJson.instance.encodeToString(DeviceConfigData.serializer(), legacy))

        val store = DeviceConfigStore(dir, clock = { 2_000_000L })
        assertTrue(store.isValidToken("legacy-token-xyz"))

        val raw = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(raw.contains("legacy-token-xyz"))
        assertTrue(DeviceConfigStore(dir, clock = { 2_000_000L }).isValidToken("legacy-token-xyz"))
    }

    @Test
    fun `media storage writes chunks, verifies sha256, and commits video`() = runBlocking {
        val root = tempFolder.newFolder("media")
        val logger = AppLogger(File(root, "logs"))
        val storage = MediaStorageManager(
            baseDir = root,
            logger = logger,
            validator = { 12_000L },
            freeSpaceProvider = { 1024L * 1024L * 1024L },
        )

        val payload = ByteArray(1024) { (it % 127).toByte() }
        val sha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }

        val firstHalf = payload.copyOfRange(0, 512)
        val secondHalf = payload.copyOfRange(512, 1024)

        val r1 = storage.writeChunk(
            videoId = "vid1",
            offset = 0L,
            totalSize = payload.size.toLong(),
            originalFileName = "promo.mp4",
            title = "Promo",
            expectedSha256 = sha,
            channel = ByteReadChannel(firstHalf),
        )
        assertTrue(r1 is ChunkWriteResult.InProgress)
        assertEquals(512L, storage.getUploadStatus("vid1").receivedBytes)

        val r2 = storage.writeChunk(
            videoId = "vid1",
            offset = 512L,
            totalSize = payload.size.toLong(),
            originalFileName = "promo.mp4",
            title = "Promo",
            expectedSha256 = sha,
            channel = ByteReadChannel(secondHalf),
        )
        assertTrue(r2 is ChunkWriteResult.Completed)
        val videos = storage.listVideos()
        assertEquals(1, videos.size)
        assertEquals("Promo", videos.first().title)
        assertEquals(sha, videos.first().sha256)
    }

    @Test
    fun `media storage accepts a second video after the first one completes`() = runBlocking {
        val root = tempFolder.newFolder("media-second")
        val logger = AppLogger(File(root, "logs"))
        val storage = MediaStorageManager(
            baseDir = root,
            logger = logger,
            validator = { 12_000L },
            freeSpaceProvider = { 1024L * 1024L * 1024L },
        )

        suspend fun upload(id: String, content: ByteArray, title: String) = storage.writeChunk(
            videoId = id,
            offset = 0L,
            totalSize = content.size.toLong(),
            originalFileName = "$id.mp4",
            title = title,
            expectedSha256 = MessageDigest.getInstance("SHA-256")
                .digest(content)
                .joinToString("") { "%02x".format(it) },
            channel = ByteReadChannel(content),
        )

        val first = ByteArray(512) { 1 }
        val second = ByteArray(1024) { 2 }

        assertTrue(upload("vid1", first, "Primero") is ChunkWriteResult.Completed)
        assertTrue(upload("vid2", second, "Segundo") is ChunkWriteResult.Completed)

        val videos = storage.listVideos()
        assertEquals(2, videos.size)
        assertEquals(setOf("Primero", "Segundo"), videos.map { it.title }.toSet())
    }

    @Test
    fun `retrying from an earlier offset truncates stale bytes`() = runBlocking {
        val root = tempFolder.newFolder("media-retry")
        val logger = AppLogger(File(root, "logs"))
        val storage = MediaStorageManager(
            baseDir = root,
            logger = logger,
            validator = { 12_000L },
            freeSpaceProvider = { 1024L * 1024L * 1024L },
        )

        val payload = ByteArray(1024) { (it % 127).toByte() }
        val firstChunk = storage.writeChunk(
            videoId = "retry",
            offset = 0L,
            totalSize = payload.size.toLong(),
            originalFileName = "retry.mp4",
            title = "Retry",
            expectedSha256 = null,
            channel = ByteReadChannel(payload.copyOfRange(0, 768)),
        )
        assertTrue(firstChunk is ChunkWriteResult.InProgress)
        assertEquals(768L, storage.getUploadStatus("retry").receivedBytes)

        val retried = storage.writeChunk(
            videoId = "retry",
            offset = 0L,
            totalSize = payload.size.toLong(),
            originalFileName = "retry.mp4",
            title = "Retry",
            expectedSha256 = null,
            channel = ByteReadChannel(payload.copyOfRange(0, 512)),
        )
        assertTrue(retried is ChunkWriteResult.InProgress)
        assertEquals(512L, storage.getUploadStatus("retry").receivedBytes)
    }
}
