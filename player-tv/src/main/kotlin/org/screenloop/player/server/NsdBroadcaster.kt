package org.screenloop.player.server

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import org.screenloop.player.data.AppLogger
import org.screenloop.shared.ScreenLoopProtocol

/**
 * Registers `_screenloop._tcp.` via Android NsdManager so controller phones
 * on the same subnet can auto-discover this TV without typing its IP.
 */
class NsdBroadcaster(
    private val context: Context,
    private val logger: AppLogger,
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var registered = false

    fun start(serviceName: String, port: Int = ScreenLoopProtocol.DEFAULT_PORT) {
        stop()
        val manager = nsdManager ?: run {
            logger.warn("NSD", "NsdManager unavailable on this device")
            return
        }

        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("screenloop_nsd")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = ScreenLoopProtocol.SERVICE_TYPE
            this.port = port
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                registered = true
                logger.info("NSD", "Registered mDNS '${serviceInfo.serviceName}' on port $port")
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                registered = false
                logger.warn("NSD", "mDNS registration failed (errorCode=$errorCode)")
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                registered = false
                logger.info("NSD", "Unregistered mDNS '${serviceInfo.serviceName}'")
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                logger.warn("NSD", "mDNS unregistration failed (errorCode=$errorCode)")
            }
        }

        registrationListener = listener
        runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            logger.error("NSD", "Failed to register NSD service", it)
        }
    }

    fun stop() {
        val listener = registrationListener
        registrationListener = null
        if (listener != null && registered) {
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registered = false
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
    }
}
