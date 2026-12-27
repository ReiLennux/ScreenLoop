package org.screenloop.controller.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.screenloop.shared.ScreenLoopProtocol
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import kotlin.coroutines.resume

data class DiscoveredTv(
    val serviceName: String,
    val host: String,
    val port: Int,
)

/**
 * Discovers Android TV players announcing `_screenloop._tcp.` on the local network
 * using Android NsdManager with serialized resolution requests.
 *
 * NsdManager does not allow starting a new discovery until the previous one has
 * stopped, so start/stop requests are serialized on the main thread and a new
 * scan waits for `onDiscoveryStopped`. Resolution requests and discovery failures
 * have timeouts/backoff too, so a lost callback cannot wedge discovery forever.
 */
class NsdDiscoveryManager(private val context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val resolveMutex = Mutex()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var wantDiscovery = false
    private var retryAttempts = 0
    private var retryRunnable: Runnable? = null
    private var stopCleanupRunnable: Runnable? = null
    private val resolvingNames = mutableSetOf<String>()
    @Volatile
    private var udpSocket: DatagramSocket? = null
    private var udpJob: Job? = null

    private val _discovered = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val discovered: StateFlow<List<DiscoveredTv>> = _discovered.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun startDiscovery() {
        mainHandler.post {
            cancelRetry()
            retryAttempts = 0
            wantDiscovery = true
            _discovered.value = emptyList()
            startUdpDiscovery()
            val active = discoveryListener
            if (active != null) {
                // Wait for onDiscoveryStopped before starting the new scan.
                requestStop(active)
            } else {
                startDiscoveryInternal()
            }
        }
    }

    fun stopDiscovery() {
        mainHandler.post {
            wantDiscovery = false
            cancelRetry()
            stopUdpDiscovery()
            val active = discoveryListener
            if (active != null) {
                requestStop(active)
            } else {
                _isScanning.value = false
                releaseMulticastLock()
            }
        }
    }

    private fun startUdpDiscovery() {
        stopUdpDiscovery()
        udpJob = scope.launch {
            val socket = runCatching {
                DatagramSocket().apply {
                    broadcast = true
                    soTimeout = UDP_RECEIVE_TIMEOUT_MS.toInt()
                }
            }.getOrElse {
                Log.w(TAG, "No se pudo abrir el socket UDP de descubrimiento", it)
                return@launch
            }
            udpSocket = socket
            val probe = ScreenLoopProtocol.encodeDiscoveryProbe()
            val buffer = ByteArray(1024)
            var nextProbeAt = 0L
            try {
                while (isActive) {
                    val now = SystemClock.elapsedRealtime()
                    if (now >= nextProbeAt) {
                        sendUdpProbe(socket, probe)
                        nextProbeAt = now + UDP_PROBE_INTERVAL_MS
                    }
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val announcement = ScreenLoopProtocol.decodeDiscoveryAnnouncement(
                            packet.data,
                            packet.offset,
                            packet.length,
                        ) ?: continue
                        val host = packet.address?.hostAddress ?: continue
                        val entry = DiscoveredTv(
                            serviceName = announcement.serviceName,
                            host = host,
                            port = announcement.port,
                        )
                        mainHandler.post {
                            if (!wantDiscovery) return@post
                            _discovered.value = (_discovered.value.filterNot {
                                it.host == entry.host && it.port == entry.port
                            } + entry).sortedBy { it.serviceName }
                        }
                    } catch (_: SocketTimeoutException) {
                        // Normal timeout: loop back to send the next probe.
                    } catch (e: Exception) {
                        if (isActive) Log.w(TAG, "Error en descubrimiento UDP", e)
                    }
                }
            } finally {
                runCatching { socket.close() }
                if (udpSocket === socket) udpSocket = null
            }
        }
    }

    private fun sendUdpProbe(socket: DatagramSocket, probe: ByteArray) {
        val targets = linkedSetOf("255.255.255.255")
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.interfaceAddresses }
                .mapNotNull { it.broadcast?.hostAddress }
                .forEach { targets += it }
        }
        for (target in targets) {
            runCatching {
                val packet = DatagramPacket(
                    probe,
                    probe.size,
                    InetAddress.getByName(target),
                    ScreenLoopProtocol.DISCOVERY_UDP_PORT,
                )
                socket.send(packet)
            }.onFailure {
                Log.w(TAG, "No se pudo enviar probe UDP a $target", it)
            }
        }
    }

    private fun stopUdpDiscovery() {
        udpJob?.cancel()
        udpJob = null
        runCatching { udpSocket?.close() }
        udpSocket = null
    }

    private fun startDiscoveryInternal() {
        if (!wantDiscovery || discoveryListener != null) return
        val manager = nsdManager ?: run {
            Log.w(TAG, "NsdManager unavailable")
            _isScanning.value = false
            return
        }
        acquireMulticastLock()

        lateinit var listener: NsdManager.DiscoveryListener
        listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                mainHandler.post {
                    if (discoveryListener !== listener) return@post
                    retryAttempts = 0
                    _isScanning.value = true
                }
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                mainHandler.post {
                    if (discoveryListener !== listener) return@post
                    if (!serviceInfo.serviceType.orEmpty().contains("screenloop")) return@post
                    val name = serviceInfo.serviceName ?: return@post
                    if (name in resolvingNames) return@post
                    resolvingNames += name
                    scope.launch {
                        try {
                            val resolved = resolveWithRetry(manager, serviceInfo) ?: run {
                                Log.w(TAG, "No se pudo resolver '$name'")
                                return@launch
                            }
                            val host = resolved.host?.hostAddress ?: return@launch
                            if (host.isEmpty()) return@launch
                            mainHandler.post {
                                if (discoveryListener !== listener) return@post
                                val entry = DiscoveredTv(
                                    serviceName = resolved.serviceName ?: name,
                                    host = host,
                                    port = resolved.port.takeIf { it > 0 }
                                        ?: ScreenLoopProtocol.DEFAULT_PORT,
                                )
                                _discovered.value = (_discovered.value.filterNot {
                                    it.host == entry.host && it.port == entry.port
                                } + entry).sortedBy { it.serviceName }
                            }
                        } finally {
                            mainHandler.post { resolvingNames -= name }
                        }
                    }
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                mainHandler.post {
                    if (discoveryListener !== listener) return@post
                    _discovered.value = _discovered.value.filterNot {
                        it.serviceName == serviceInfo.serviceName
                    }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                mainHandler.post { finishStop(listener) }
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                mainHandler.post {
                    if (discoveryListener !== listener) return@post
                    Log.w(TAG, "discoverServices falló (errorCode=$errorCode)")
                    discoveryListener = null
                    _isScanning.value = false
                    scheduleRetry()
                }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                mainHandler.post {
                    if (discoveryListener !== listener) return@post
                    Log.w(TAG, "stopServiceDiscovery falló (errorCode=$errorCode)")
                    finishStop(listener)
                }
            }
        }

        discoveryListener = listener
        runCatching {
            manager.discoverServices(ScreenLoopProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            Log.w(TAG, "No se pudo iniciar el descubrimiento", it)
            if (discoveryListener === listener) {
                discoveryListener = null
                _isScanning.value = false
                scheduleRetry()
            }
        }
    }

    private fun requestStop(listener: NsdManager.DiscoveryListener) {
        _isScanning.value = false
        val cleanup = Runnable {
            stopCleanupRunnable = null
            if (discoveryListener === listener) {
                Log.w(TAG, "onDiscoveryStopped no llegó; se libera el listener")
                discoveryListener = null
                drainAfterStop()
            }
        }
        stopCleanupRunnable = cleanup
        mainHandler.postDelayed(cleanup, STOP_TIMEOUT_MS)
        runCatching {
            nsdManager?.stopServiceDiscovery(listener)
        }.onFailure {
            Log.w(TAG, "No se pudo detener el descubrimiento", it)
            finishStop(listener)
        }
    }

    private fun finishStop(listener: NsdManager.DiscoveryListener) {
        if (discoveryListener !== listener) return
        discoveryListener = null
        stopCleanupRunnable?.let { mainHandler.removeCallbacks(it) }
        stopCleanupRunnable = null
        _isScanning.value = false
        drainAfterStop()
    }

    private fun drainAfterStop() {
        if (wantDiscovery && discoveryListener == null) {
            startDiscoveryInternal()
        } else if (!wantDiscovery) {
            releaseMulticastLock()
        }
    }

    private fun scheduleRetry() {
        if (!wantDiscovery) {
            releaseMulticastLock()
            return
        }
        cancelRetry()
        retryAttempts++
        val delayMs = (RETRY_BASE_MS * retryAttempts).coerceAtMost(RETRY_MAX_MS)
        val task = Runnable {
            retryRunnable = null
            if (wantDiscovery && discoveryListener == null) {
                startDiscoveryInternal()
            }
        }
        retryRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelRetry() {
        retryRunnable?.let { mainHandler.removeCallbacks(it) }
        retryRunnable = null
    }

    private fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        runCatching {
            val wifi = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("screenloop_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.onFailure {
            Log.w(TAG, "No se pudo adquirir el MulticastLock", it)
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private suspend fun resolveWithRetry(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
    ): NsdServiceInfo? {
        repeat(RESOLVE_ATTEMPTS) { attempt ->
            val resolved = resolveSequentially(manager, serviceInfo)
            if (resolved != null) return resolved
            if (attempt < RESOLVE_ATTEMPTS - 1) delay(RESOLVE_RETRY_DELAY_MS)
        }
        return null
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveSequentially(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
    ): NsdServiceInfo? = resolveMutex.withLock {
        withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val listener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        Log.w(TAG, "resolveService falló para '${info.serviceName}' (errorCode=$errorCode)")
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        if (cont.isActive) cont.resume(info)
                    }
                }
                runCatching { manager.resolveService(serviceInfo, listener) }
                    .onFailure {
                        Log.w(TAG, "No se pudo lanzar resolveService", it)
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }
    }

    private companion object {
        const val TAG = "ScreenLoopNSD"
        const val RESOLVE_TIMEOUT_MS = 4000L
        const val RESOLVE_ATTEMPTS = 2
        const val RESOLVE_RETRY_DELAY_MS = 400L
        const val STOP_TIMEOUT_MS = 1500L
        const val RETRY_BASE_MS = 1000L
        const val RETRY_MAX_MS = 5000L
        const val UDP_PROBE_INTERVAL_MS = 1500L
        const val UDP_RECEIVE_TIMEOUT_MS = 500L
    }
}
