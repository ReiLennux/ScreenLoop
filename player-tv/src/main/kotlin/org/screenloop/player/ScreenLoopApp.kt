package org.screenloop.player

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import org.screenloop.player.data.AppLogger
import org.screenloop.player.data.DeviceConfigStore
import org.screenloop.player.data.MediaStorageManager
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.player.playback.PlayerController

/**
 * Application del reproductor de TV.
 *
 * Hilt es la raíz de composición: los singletons se declaran en `di/AppModule` y
 * se inyectan aquí para que los puntos que no son componentes de Hilt (como el
 * receiver de arranque) puedan seguir accediendo a ellos.
 */
@HiltAndroidApp
class ScreenLoopApp : Application() {

    @Inject
    lateinit var logger: AppLogger

    @Inject
    lateinit var configStore: DeviceConfigStore

    @Inject
    lateinit var storageManager: MediaStorageManager

    @Inject
    lateinit var playlistRepository: PlaylistRepository

    @Inject
    lateinit var playerController: PlayerController

    override fun onCreate() {
        super.onCreate()
        logger.info("App", "ScreenLoop TV started (${BuildConfig.VERSION_NAME})")
    }
}
