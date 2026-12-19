package org.screenloop.player.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.screenloop.player.R
import org.screenloop.player.data.AmbientColorExtractor
import org.screenloop.player.data.AppLogger
import org.screenloop.player.data.DeviceConfigStore
import org.screenloop.player.data.MediaStorageManager
import org.screenloop.player.data.PlaylistRepository
import org.screenloop.player.playback.PlayerController
import org.screenloop.player.server.NsdBroadcaster
import org.screenloop.player.server.ScreenLoopServer
import org.screenloop.player.server.UdpDiscoveryResponder
import org.screenloop.player.ui.MainActivity
import org.screenloop.shared.ScreenLoopProtocol

/**
 * Persistent Foreground Service hosting the embedded Ktor HTTP server and mDNS
 * announcement so Fire OS does not terminate remote management in the background.
 */
@AndroidEntryPoint
class SignageService : Service() {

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

    @Inject
    lateinit var ambientColorExtractor: AmbientColorExtractor

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server: ScreenLoopServer? = null
    private var nsdBroadcaster: NsdBroadcaster? = null
    private var udpDiscoveryResponder: UdpDiscoveryResponder? = null
    private var nameObserverJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        server = ScreenLoopServer(
            context = this,
            port = ScreenLoopProtocol.DEFAULT_PORT,
            configStore = configStore,
            storageManager = storageManager,
            playlistRepository = playlistRepository,
            playerController = playerController,
            ambientColorExtractor = ambientColorExtractor,
            logger = logger,
        ).also { it.start() }

        val nsd = NsdBroadcaster(this, logger)
        nsdBroadcaster = nsd
        val udpDiscovery = UdpDiscoveryResponder(
            nameProvider = { configStore.deviceName.value },
            httpPort = ScreenLoopProtocol.DEFAULT_PORT,
            logger = logger,
        )
        udpDiscoveryResponder = udpDiscovery
        udpDiscovery.start()
        nameObserverJob = scope.launch {
            configStore.deviceName.collect { name ->
                nsd.start(serviceName = name, port = ScreenLoopProtocol.DEFAULT_PORT)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        nameObserverJob?.cancel()
        udpDiscoveryResponder?.stop()
        nsdBroadcaster?.stop()
        server?.stop()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "screenloop_service"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, SignageService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
