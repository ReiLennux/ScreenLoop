package org.screenloop.controller.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.screenloop.shared.ScreenLoopProtocol
import java.net.Inet4Address
import kotlin.coroutines.resume

data class DiscoveredTv(
    val serviceName: String,
    val host: String,
    val port: Int,
)

/**
 * Discovers Fire TV players announcing `_screenloop._tcp.` on the local network
 * using Android NsdManager with serialized resolution requests.
 */
class NsdDiscoveryManager(private val context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resolveMutex = Mutex()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private val _discovered = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val discovered: StateFlow<List<DiscoveredTv>> = _discovered.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun startDiscovery() {
        stopDiscovery()
        val manager = nsdManager ?: return

        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("screenloop_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        _discovered.value = emptyList()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _isScanning.value = true
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("screenloop")) return
                scope.launch {
                    val resolved = resolveSequentially(manager, serviceInfo) ?: return@launch
                    val host = resolved.host?.let { addr ->
                        if (addr is Inet4Address) addr.hostAddress else addr.hostAddress
                    } ?: return@launch
                    val entry = DiscoveredTv(
                        serviceName = resolved.serviceName ?: serviceInfo.serviceName,
                        host = host,
                        port = resolved.port.takeIf { it > 0 } ?: ScreenLoopProtocol.DEFAULT_PORT,
                    )
                    _discovered.value = (_discovered.value.filterNot {
                        it.host == entry.host && it.port == entry.port
                    } + entry).sortedBy { it.serviceName }
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _discovered.value = _discovered.value.filterNot {
                    it.serviceName == serviceInfo.serviceName
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _isScanning.value = false
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isScanning.value = false
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isScanning.value = false
            }
        }

        discoveryListener = listener
        runCatching {
            manager.discoverServices(ScreenLoopProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            _isScanning.value = false
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null) {
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        _isScanning.value = false
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveSequentially(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
    ): NsdServiceInfo? = resolveMutex.withLock {
        suspendCancellableCoroutine { cont ->
            manager.resolveService(
                serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        if (cont.isActive) cont.resume(info)
                    }
                },
            )
        }
    }
}
