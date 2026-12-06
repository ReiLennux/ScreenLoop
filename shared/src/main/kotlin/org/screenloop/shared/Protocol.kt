package org.screenloop.shared

import java.net.URI

/**
 * Shared protocol constants and QR/address parsing helpers used by both
 * the Fire TV player server and the Android controller client.
 */
object ScreenLoopProtocol {
    /** mDNS / NSD service type advertised by Fire TV players on the local network. */
    const val SERVICE_TYPE = "_screenloop._tcp."

    /** Default HTTP server port on the Fire TV. */
    const val DEFAULT_PORT = 8765

    /** Default chunk size (4 MiB) for resumable video uploads. */
    const val CHUNK_SIZE_BYTES = 4 * 1024 * 1024

    /** Pairing PIN length and validity duration. */
    const val PIN_LENGTH = 6
    const val PIN_TTL_MS = 5 * 60 * 1000L
    const val MAX_PIN_ATTEMPTS = 5
    const val PIN_LOCKOUT_MS = 60 * 1000L

    /** Custom HTTP headers for chunked resumable uploads. */
    const val HEADER_UPLOAD_OFFSET = "X-Upload-Offset"
    const val HEADER_TOTAL_SIZE = "X-Total-Size"
    const val HEADER_FILE_SHA256 = "X-File-Sha256"
    const val HEADER_FILE_NAME = "X-File-Name"
    const val HEADER_VIDEO_TITLE = "X-Video-Title"

    /** Supported player control actions. */
    const val ACTION_PLAY = "play"
    const val ACTION_PAUSE = "pause"
    const val ACTION_NEXT = "next"
    const val ACTION_RELOAD = "reload"

    /** Formats the canonical HTTP endpoint URL shown in QR codes on the TV. */
    fun formatEndpointUrl(host: String, port: Int = DEFAULT_PORT): String {
        val cleanHost = host.trim()
        val formattedHost = if (cleanHost.contains(":") && !cleanHost.startsWith("[")) {
            "[$cleanHost]"
        } else {
            cleanHost
        }
        return "http://$formattedHost:$port"
    }

    /**
     * Parses a manual address or scanned QR payload such as:
     * - `http://192.168.1.50:8765`
     * - `192.168.1.50:8765`
     * - `192.168.1.50`
     */
    fun parseEndpoint(raw: String): EndpointAddress? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val normalized = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        return try {
            val uri = URI(normalized)
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val port = if (uri.port in 1..65535) uri.port else DEFAULT_PORT
            EndpointAddress(host = host, port = port)
        } catch (_: Exception) {
            null
        }
    }
}

data class EndpointAddress(
    val host: String,
    val port: Int = ScreenLoopProtocol.DEFAULT_PORT,
)
