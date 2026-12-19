package org.screenloop.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class AmbientColorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `track interpolates colors between frames and clamps at ends`() {
        val track = AmbientTrack(
            videoId = "v1",
            durationMs = 3000L,
            frames = listOf(
                AmbientFrame(atMs = 0L, leftColor = 0xFF000000.toInt(), rightColor = 0xFF0000FF.toInt()),
                AmbientFrame(atMs = 2000L, leftColor = 0xFFFFFFFF.toInt(), rightColor = 0xFF00FF00.toInt()),
            ),
        )

        val start = track.colorsAt(0L)!!
        assertEquals(0xFF000000.toInt(), start.first)

        val middle = track.colorsAt(1000L)!!
        assertEquals(0xFF7F7F7F.toInt(), middle.first)
        assertEquals(0xFF007F7F.toInt(), middle.second)

        val end = track.colorsAt(2500L)!!
        assertEquals(0xFFFFFFFF.toInt(), end.first)
        assertEquals(0xFF00FF00.toInt(), end.second)
    }

    @Test
    fun `empty track returns no colors`() {
        assertEquals(null, AmbientTrack("v1").colorsAt(1500L))
    }

    @Test
    fun `average edge colors reads left and right border columns`() {
        // 8x1: left edge = 1 column, right edge = 1 column.
        val pixels = IntArray(8) { index ->
            when (index) {
                0 -> 0xFFFF0000.toInt() // left red
                7 -> 0xFF0000FF.toInt() // right blue
                else -> 0xFF00FF00.toInt()
            }
        }

        val (left, right) = averageEdgeColors(pixels, width = 8, height = 1)!!
        assertEquals(0xFFFF0000.toInt(), left)
        assertEquals(0xFF0000FF.toInt(), right)
    }

    @Test
    fun `repository persists ambient tracks and removes them`() {
        val dir = tempFolder.newFolder("ambient")
        val logger = AppLogger(File(dir, "logs"))
        val repo = AmbientColorRepository(dir, logger)
        val track = AmbientTrack(
            videoId = "vid1",
            durationMs = 2000L,
            frames = listOf(AmbientFrame(0L, 0xFF112233.toInt(), 0xFF445566.toInt())),
        )

        repo.upsertTrack(track)
        assertTrue(File(dir, "ambient.json").exists())

        val reloaded = AmbientColorRepository(dir, logger)
        assertEquals(track, reloaded.getTrack("vid1"))

        reloaded.removeTrack("vid1")
        assertFalse(File(dir, "ambient.json").readText().contains("vid1"))
        assertEquals(null, AmbientColorRepository(dir, logger).getTrack("vid1"))
    }

    @Test
    fun `display mode is persisted per screen and defaults to adjust`() {
        val dir = tempFolder.newFolder("cfg-mode")
        val store = DeviceConfigStore(dir, clock = { 1_000_000L })
        assertEquals(VideoDisplayMode.ADJUST, store.displayMode.value)

        store.setDisplayMode(VideoDisplayMode.AMBIENT)
        assertEquals(VideoDisplayMode.AMBIENT, store.displayMode.value)
        assertEquals(
            VideoDisplayMode.AMBIENT,
            DeviceConfigStore(dir, clock = { 1_000_000L }).displayMode.value,
        )
    }

    @Test
    fun `side images persist, adjust scale and fit, and clear cleanly`() {
        val dir = tempFolder.newFolder("cfg-side")
        val store = DeviceConfigStore(dir, clock = { 1_000_000L })
        assertTrue(store.sideImages.value.isEmpty())

        store.saveSideImage(SideImageSlot.LEFT, ByteArrayInputStream(byteArrayOf(1, 2, 3)))
        store.saveSideImage(SideImageSlot.RIGHT, ByteArrayInputStream(byteArrayOf(4, 5, 6)))
        val leftPath = store.sideImages.value[SideImageSlot.LEFT]
        assertTrue(leftPath != null && File(leftPath).exists())

        store.setSideImageScale(5f)
        assertTrue(kotlin.math.abs(store.sideImageScale.value - 1.6f) < 0.001f)
        store.setSideImageScale(0.1f)
        assertTrue(kotlin.math.abs(store.sideImageScale.value - 0.4f) < 0.001f)
        store.setSideImageFit(SideImageFit.CROP)

        val reloaded = DeviceConfigStore(dir, clock = { 1_000_000L })
        assertTrue(kotlin.math.abs(reloaded.sideImageScale.value - 0.4f) < 0.001f)
        assertEquals(SideImageFit.CROP, reloaded.sideImageFit.value)
        assertTrue(reloaded.sideImages.value.containsKey(SideImageSlot.LEFT))
        assertTrue(reloaded.sideImages.value.containsKey(SideImageSlot.RIGHT))

        reloaded.clearSideImage(SideImageSlot.LEFT)
        assertFalse(reloaded.sideImages.value.containsKey(SideImageSlot.LEFT))
        assertFalse(File(leftPath!!).exists())
        assertTrue(reloaded.sideImages.value.containsKey(SideImageSlot.RIGHT))
    }
}
