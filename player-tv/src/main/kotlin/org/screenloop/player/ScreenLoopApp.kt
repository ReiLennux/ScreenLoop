package org.screenloop.player

import android.app.Application
import org.screenloop.player.data.AppLogger
import org.screenloop.player.data.DeviceConfigStore
import org.screenloop.player.data.MediaStorageManager
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.player.playback.PlayerController
import java.io.File

class ScreenLoopApp : Application() {

    lateinit var logger: AppLogger
        private set

    lateinit var configStore: DeviceConfigStore
        private set

    lateinit var storageManager: MediaStorageManager
        private set

    lateinit var playlistRepository: PlaylistRepository
        private set

    lateinit var playerController: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        val mediaRoot = getExternalFilesDir(null) ?: filesDir
        logger = AppLogger(File(filesDir, "logs")).also {
            it.installCrashHandler()
            it.info("App", "ScreenLoop TV started (${BuildConfig.VERSION_NAME})")
        }
        configStore = DeviceConfigStore(File(filesDir, "config"))
        storageManager = MediaStorageManager(mediaRoot, logger)
        playlistRepository = PlaylistRepository(filesDir, logger)
        playerController = PlayerController(
            appContext = applicationContext,
            playlistRepository = playlistRepository,
            storageManager = storageManager,
            logger = logger,
        )
    }
}
