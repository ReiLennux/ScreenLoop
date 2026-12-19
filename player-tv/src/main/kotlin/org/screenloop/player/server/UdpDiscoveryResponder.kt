package org.screenloop.player.server

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.screenloop.player.data.AppLogger
import org.screenloop.shared.ScreenLoopProtocol
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException

/**
 * Answers the controller's UDP broadcast probes with the TV's current endpoint.
 *
 * This is a fallback for networks/devices where Android NsdManager mDNS fails.
 * It shares the LAN only and runs alongside [NsdBroadcaster].
 */
class UdpDiscoveryResponder(
    private val nameProvider: () -> String,
    private val httpPort: Int = ScreenLoopProtocol.DEFAULT_PORT,
    private val logger: AppLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var running = false

    @Volatile
    private var socket: DatagramSocket? = null
    private var job: Job? = null

    fun start() {
        if (running) return
        running = true
        job = scope.launch {
            val bound = runCatching {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(ScreenLoopProtocol.DISCOVERY_UDP_PORT))
                }
            }.getOrElse {
                logger.warn("UDP", "Could not bind discovery port: ${it.message}")
                running = false
                return@launch
            }
            socket = bound
            bound.soTimeout = RECEIVE_TIMEOUT_MS
            val buffer = ByteArray(512)
            try {
                while (isActive && running) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        bound.receive(packet)
                        if (!ScreenLoopProtocol.isDiscoveryProbe(
                                packet.data,
                                packet.offset,
                                packet.length,
                            )
                        ) {
                            continue
                        }
                        val name = nameProvider().trim().ifEmpty { DEFAULT_NAME }
                        val payload = ScreenLoopProtocol.encodeDiscoveryAnnouncement(name, httpPort)
                        bound.send(
                            DatagramPacket(
                                payload,
                                payload.size,
                                packet.address,
                                packet.port,
                            ),
                        )
                    } catch (_: SocketTimeoutException) {
                        // Keep waiting for probes.
                    } catch (e: SocketException) {
                        if (isActive && running) {
                            Log.w(TAG, "UDP discovery socket error", e)
                            logger.warn("UDP", "Discovery socket error: ${e.message}")
                        }
                    } catch (e: Exception) {
                        if (isActive && running) {
                            Log.w(TAG, "Failed to answer discovery probe", e)
                        }
                    }
                }
            } finally {
                runCatching { bound.close() }
                if (socket === bound) socket = null
            }
        }
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        socket = null
        job?.cancel()
        job = null
    }

    private companion object {
        const val TAG = "ScreenLoopDiscovery"
        const val DEFAULT_NAME = "ScreenLoop TV"
        const val RECEIVE_TIMEOUT_MS = 1000
    }
}
