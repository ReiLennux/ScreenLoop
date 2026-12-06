package org.screenloop.controller

import android.app.Application
import org.screenloop.controller.data.NsdDiscoveryManager
import org.screenloop.controller.data.ScreenRepository
import org.screenloop.controller.data.TvApiClient

class ControllerApp : Application() {

    lateinit var screenRepository: ScreenRepository
        private set

    lateinit var apiClient: TvApiClient
        private set

    lateinit var nsdDiscoveryManager: NsdDiscoveryManager
        private set

    override fun onCreate() {
        super.onCreate()
        screenRepository = ScreenRepository(filesDir)
        apiClient = TvApiClient()
        nsdDiscoveryManager = NsdDiscoveryManager(applicationContext)
    }
}
