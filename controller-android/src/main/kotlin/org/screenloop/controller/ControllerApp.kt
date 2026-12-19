package org.screenloop.controller

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application de ScreenLoop Control.
 *
 * Hilt es la raíz de composición: los objetos de `data/` y `upload/` se crean en
 * `di/AppModule` y se inyectan en la Activity, el ViewModel y los workers.
 * También aporta la factoría de workers a WorkManager para que los de subida
 * reciban sus dependencias por inyección.
 */
@HiltAndroidApp
class ControllerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
