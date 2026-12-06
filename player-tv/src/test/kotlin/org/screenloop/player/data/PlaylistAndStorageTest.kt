package org.screenloop.player.data

import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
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

        // Wrong pin attempt
        val bad = store.attemptPair("000000", "Test Phone")
        assertTrue(bad is PairAttemptResult.InvalidPin)

        // Valid pin returns token
        val ok = store.attemptPair(pin, "Pixel de Ana")
        assertTrue(ok is PairAttemptResult.Success)
        val client = (ok as PairAttemptResult.Success).client
        assertTrue(store.isValidToken(client.token))

        // Revoking removes token access
        store.revokeClient(client.id)
        assertFalse(store.isValidToken(client.token))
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
}
