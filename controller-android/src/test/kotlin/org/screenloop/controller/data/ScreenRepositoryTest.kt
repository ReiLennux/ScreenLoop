package org.screenloop.controller.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ScreenRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `stores bearer tokens encrypted and reloads them`() {
        val dir = tempFolder.newFolder("screens")
        val repo = ScreenRepository(dir)
        val screen = SavedScreen("tv-1", "TV Salón", "10.0.0.5", 8765, "token-secreto-123")

        repo.upsertScreen(screen)

        val raw = String(File(dir, "screens.json").readBytes(), Charsets.ISO_8859_1)
        assertFalse(raw.contains("token-secreto-123"))

        val reloaded = ScreenRepository(dir)
        assertEquals(screen, reloaded.getScreen("tv-1"))

        reloaded.removeScreen("tv-1")
        assertTrue(ScreenRepository(dir).screens.value.isEmpty())
    }

    @Test
    fun `migrates plaintext file to encrypted storage`() {
        val dir = tempFolder.newFolder("screens-legacy")
        val file = File(dir, "screens.json")
        file.writeText(
            """{"screens":[{"deviceId":"tv-1","name":"TV","host":"10.0.0.5","port":8765,"token":"legacy-token","lastConnectedEpochMs":123}]}""",
        )

        val repo = ScreenRepository(dir)
        assertEquals("legacy-token", repo.getScreen("tv-1")?.token)

        val raw = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(raw.contains("legacy-token"))
        assertEquals("legacy-token", ScreenRepository(dir).getScreen("tv-1")?.token)
    }
}
