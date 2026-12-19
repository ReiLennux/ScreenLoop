package org.screenloop.player.server

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import org.screenloop.player.data.AppLogger
import org.screenloop.shared.ScreenLoopProtocol

/**
 * Registers `_screenloop._tcp.` via Android NsdManager so controller phones
 * on the same subnet can auto-discover this TV without typing its IP.
 *
 * Registration is driven by a small state machine on the main thread: NsdManager
 * rejects overlapping register/unregister calls, so name changes and stop
 * requests wait for the previous callback. Failed registrations are retried with
 * backoff, which covers boot-time races where WiFi is not ready yet.
 */
class NsdBroadcaster(
    private val context: Context,
    private val logger: AppLogger,
) {
    private enum class State { IDLE, REGISTERING, REGISTERED, UNREGISTERING }

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var multicastLock: WifiManager.MulticastLock? = null

    private var state = State.IDLE
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var activeName: String? = null
    private var activePort = 0
    private var desiredName: String? = null
    private var desiredPort = 0
    private var retryAttempts = 0
    private var retryRunnable: Runnable? = null
    private var unregisterCleanupRunnable: Runnable? = null

    fun start(serviceName: String, port: Int = ScreenLoopProtocol.DEFAULT_PORT) {
        val name = serviceName.trim().ifEmpty { DEFAULT_NAME }
        mainHandler.post {
            cancelRetry()
            retryAttempts = 0
            desiredName = name
            desiredPort = port
            reconcile()
        }
    }

    fun stop() {
        mainHandler.post {
            desiredName = null
            cancelRetry()
            reconcile()
        }
    }

    private fun reconcile() {
        when (state) {
            State.IDLE -> {
                val name = desiredName
                if (name == null) {
                    releaseMulticastLock()
                } else {
                    beginRegistration(name, desiredPort)
                }
            }

            State.REGISTERED -> {
                if (desiredName != activeName || desiredPort != activePort) {
                    beginUnregistration()
                }
            }

            State.REGISTERING, State.UNREGISTERING -> Unit
        }
    }

    private fun beginRegistration(name: String, port: Int) {
        val manager = nsdManager ?: run {
            logger.warn("NSD", "NsdManager unavailable on this device")
            releaseMulticastLock()
            return
        }
        acquireMulticastLock()

        val info = NsdServiceInfo().apply {
            this.serviceName = name
            this.serviceType = ScreenLoopProtocol.SERVICE_TYPE
            this.port = port
        }

        lateinit var listener: NsdManager.RegistrationListener
        listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                mainHandler.post {
                    if (registrationListener !== listener) return@post
                    state = State.REGISTERED
                    retryAttempts = 0
                    logger.info("NSD", "Registered mDNS '${serviceInfo.serviceName}' on port $port")
                    reconcile()
                }
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                mainHandler.post {
                    if (registrationListener !== listener) return@post
                    logger.warn("NSD", "mDNS registration failed (errorCode=$errorCode)")
                    registrationListener = null
                    activeName = null
                    activePort = 0
                    state = State.IDLE
                    scheduleRetryIfNeeded()
                }
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                mainHandler.post {
                    if (registrationListener !== listener) return@post
                    logger.info("NSD", "Unregistered mDNS '${serviceInfo.serviceName}'")
                    finishUnregistration()
                }
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                mainHandler.post {
                    if (registrationListener !== listener) return@post
                    logger.warn("NSD", "mDNS unregistration failed (errorCode=$errorCode)")
                    finishUnregistration(scheduleRetry = true)
                }
            }
        }

        state = State.REGISTERING
        registrationListener = listener
        activeName = name
        activePort = port
        runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            logger.error("NSD", "Failed to register NSD service", it)
            registrationListener = null
            activeName = null
            activePort = 0
            state = State.IDLE
            scheduleRetryIfNeeded()
        }
    }

    private fun beginUnregistration() {
        val manager = nsdManager
        val listener = registrationListener
        if (manager == null || listener == null) {
            finishUnregistration()
            return
        }
        state = State.UNREGISTERING
        val cleanup = Runnable {
            unregisterCleanupRunnable = null
            if (registrationListener === listener && state == State.UNREGISTERING) {
                logger.warn("NSD", "mDNS unregistration callback timed out")
                finishUnregistration(scheduleRetry = true)
            }
        }
        unregisterCleanupRunnable = cleanup
        mainHandler.postDelayed(cleanup, UNREGISTER_TIMEOUT_MS)
        runCatching {
            manager.unregisterService(listener)
        }.onFailure {
            logger.warn("NSD", "Failed to call unregisterService: ${it.message}")
            finishUnregistration(scheduleRetry = true)
        }
    }

    private fun finishUnregistration(scheduleRetry: Boolean = false) {
        unregisterCleanupRunnable?.let { mainHandler.removeCallbacks(it) }
        unregisterCleanupRunnable = null
        registrationListener = null
        activeName = null
        activePort = 0
        state = State.IDLE
        if (scheduleRetry && desiredName != null) {
            scheduleRetryIfNeeded()
        } else if (desiredName == null) {
            releaseMulticastLock()
        } else {
            reconcile()
        }
    }

    private fun scheduleRetryIfNeeded() {
        if (desiredName == null) {
            releaseMulticastLock()
            return
        }
        cancelRetry()
        retryAttempts++
        val delayMs = (RETRY_BASE_MS * retryAttempts).coerceAtMost(RETRY_MAX_MS)
        logger.warn("NSD", "Retrying mDNS registration in ${delayMs} ms")
        val task = Runnable {
            retryRunnable = null
            reconcile()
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
            multicastLock = wifi?.createMulticastLock("screenloop_nsd")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.onFailure {
            logger.warn("NSD", "Failed to acquire MulticastLock: ${it.message}")
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private companion object {
        const val DEFAULT_NAME = "ScreenLoop TV"
        const val RETRY_BASE_MS = 1000L
        const val RETRY_MAX_MS = 5000L
        const val UNREGISTER_TIMEOUT_MS = 2000L
    }
}
