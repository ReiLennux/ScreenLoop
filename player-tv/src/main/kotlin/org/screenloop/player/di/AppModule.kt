package org.screenloop.player.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.screenloop.player.data.AmbientColorExtractor
import org.screenloop.player.data.AmbientColorRepository
import org.screenloop.player.data.AppLogger
import org.screenloop.player.data.DeviceConfigStore
import org.screenloop.player.data.MediaStorageManager
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.player.playback.PlayerController
import java.io.File
import javax.inject.Singleton

/**
 * Contenedor de dependencias del reproductor de TV.
 *
 * Los singletons se crean aquí en el mismo orden que los usaba `ScreenLoopApp`:
 * primero el logger (que instala el manejador de crashes), después el almacén de
 * configuración y por último el controlador de reproducción, que depende de los
 * repositorios.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideLogger(@ApplicationContext context: Context): AppLogger =
        AppLogger(File(context.filesDir, "logs")).also { it.installCrashHandler() }

    @Provides
    @Singleton
    fun provideConfigStore(@ApplicationContext context: Context): DeviceConfigStore =
        DeviceConfigStore(File(context.filesDir, "config"))

    @Provides
    @Singleton
    fun provideStorageManager(
        @ApplicationContext context: Context,
        logger: AppLogger,
    ): MediaStorageManager = MediaStorageManager(
        baseDir = context.getExternalFilesDir(null) ?: context.filesDir,
        logger = logger,
    )

    @Provides
    @Singleton
    fun provideAmbientColorRepository(
        @ApplicationContext context: Context,
        logger: AppLogger,
    ): AmbientColorRepository = AmbientColorRepository(context.filesDir, logger)

    @Provides
    @Singleton
    fun provideAmbientColorExtractor(
        repository: AmbientColorRepository,
        logger: AppLogger,
    ): AmbientColorExtractor = AmbientColorExtractor(repository, logger)

    @Provides
    @Singleton
    fun providePlaylistRepository(
        @ApplicationContext context: Context,
        logger: AppLogger,
    ): PlaylistRepository = PlaylistRepository(context.filesDir, logger)

    @Provides
    @Singleton
    fun providePlayerController(
        @ApplicationContext context: Context,
        playlistRepository: PlaylistRepository,
        storageManager: MediaStorageManager,
        logger: AppLogger,
    ): PlayerController = PlayerController(
        appContext = context,
        playlistRepository = playlistRepository,
        storageManager = storageManager,
        logger = logger,
    )
}
