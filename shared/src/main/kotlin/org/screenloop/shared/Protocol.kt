package org.screenloop.shared

import java.net.URI

/**
 * Shared protocol constants and QR/address parsing helpers used by both
 * the Android TV player server and the Android controller client.
 */
object ScreenLoopProtocol {
    /** mDNS / NSD service type advertised by Android TV players on the local network. */
    const val SERVICE_TYPE = "_screenloop._tcp."

    /** Default HTTP server port on the TV. */
    const val DEFAULT_PORT = 8765

    /** UDP port used by the ScreenLoop LAN discovery fallback. */
    const val DISCOVERY_UDP_PORT = 8766

    private const val DISCOVERY_PROBE_TEXT = "SCREENLOOP_DISCOVER_V1"

    /** Default chunk size (4 MiB) for resumable video uploads. */
    const val CHUNK_SIZE_BYTES = 4 * 1024 * 1024

    /** Identificadores de las ranuras de imágenes laterales del modo ambiente. */
    const val SIDE_IMAGE_SLOT_LEFT = "left"
    const val SIDE_IMAGE_SLOT_RIGHT = "right"

    /** Tamaño máximo aceptado para una imagen lateral. */
    const val MAX_SIDE_IMAGE_BYTES = 10L * 1024 * 1024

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

    /**
     * Percent-encodes a value for use in an HTTP header. Emoji, accents and
     * other non-ASCII characters become ASCII `%HH` sequences so OkHttp/Ktor
     * never reject the header with "Unexpected char".
     */
    fun encodeHeaderValue(value: String): String = buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val code = byte.toInt() and 0xFF
            val char = code.toChar()
            if (char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' ||
                char == '-' || char == '.' || char == '_' || char == '~'
            ) {
                append(char)
            } else {
                append('%')
                append(HEADER_HEX[code shr 4])
                append(HEADER_HEX[code and 0xF])
            }
        }
    }

    /**
     * Decodes a value produced by [encodeHeaderValue]. Raw ASCII values from
     * older clients pass through unchanged, including a literal `%` that is
     * not followed by two hex digits.
     */
    fun decodeHeaderValue(value: String): String {
        val out = java.io.ByteArrayOutputStream(value.length)
        var i = 0
        while (i < value.length) {
            val char = value[i]
            if (char == '%' && i + 2 < value.length) {
                val high = hexDigit(value[i + 1])
                val low = hexDigit(value[i + 2])
                if (high >= 0 && low >= 0) {
                    out.write((high shl 4) or low)
                    i += 3
                    continue
                }
            }
            if (Character.isHighSurrogate(char) && i + 1 < value.length &&
                Character.isLowSurrogate(value[i + 1])
            ) {
                val pair = value.substring(i, i + 2)
                val pairBytes = pair.toByteArray(Charsets.UTF_8)
                out.write(pairBytes, 0, pairBytes.size)
                i += 2
                continue
            }
            val bytes = char.toString().toByteArray(Charsets.UTF_8)
            out.write(bytes, 0, bytes.size)
            i++
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    private fun hexDigit(char: Char): Int = when (char) {
        in '0'..'9' -> char - '0'
        in 'a'..'f' -> char - 'a' + 10
        in 'A'..'F' -> char - 'A' + 10
        else -> -1
    }

    private const val HEADER_HEX = "0123456789ABCDEF"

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
        val trimmed = raw.filterNot { it.isWhitespace() }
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

    /** Payload sent by the controller to discover ScreenLoop TVs over UDP. */
    fun encodeDiscoveryProbe(): ByteArray = DISCOVERY_PROBE_TEXT.toByteArray(Charsets.UTF_8)

    /** Returns true when the datagram is a ScreenLoop discovery probe. */
    fun isDiscoveryProbe(data: ByteArray, offset: Int = 0, length: Int = data.size): Boolean {
        if (length != DISCOVERY_PROBE_TEXT.length) return false
        val text = String(data, offset, length, Charsets.UTF_8)
        return text == DISCOVERY_PROBE_TEXT
    }

    /** Encodes the TV announcement used to answer UDP discovery probes. */
    fun encodeDiscoveryAnnouncement(
        serviceName: String,
        port: Int = DEFAULT_PORT,
    ): ByteArray = ScreenLoopJson.instance
        .encodeToString(
            DiscoveryAnnouncement.serializer(),
            DiscoveryAnnouncement(serviceName = serviceName, port = port),
        )
        .toByteArray(Charsets.UTF_8)

    /** Decodes a TV announcement, ignoring malformed packets. */
    fun decodeDiscoveryAnnouncement(
        data: ByteArray,
        offset: Int = 0,
        length: Int = data.size,
    ): DiscoveryAnnouncement? = runCatching {
        ScreenLoopJson.instance.decodeFromString(
            DiscoveryAnnouncement.serializer(),
            String(data, offset, length, Charsets.UTF_8),
        )
    }.getOrNull()?.takeIf { it.serviceName.isNotBlank() && it.port in 1..65535 }

    private val IPV4_PATTERN = Regex("""\d{1,3}(?:\.\d{1,3}){3}""")

    /**
     * Returns true when a scanned QR payload matches the endpoint URL shown on
     * ScreenLoop TVs (`http://<ipv4>:8765`). The controller uses this to reject
     * QR codes that do not come from a ScreenLoop screen while scanning.
     */
    fun isScreenLoopQrContent(raw: String): Boolean {
        val endpoint = parseEndpoint(raw) ?: return false
        return endpoint.port == DEFAULT_PORT && IPV4_PATTERN.matches(endpoint.host)
    }
}

data class EndpointAddress(
    val host: String,
    val port: Int = ScreenLoopProtocol.DEFAULT_PORT,
)

@kotlinx.serialization.Serializable
data class DiscoveryAnnouncement(
    val serviceName: String,
    val port: Int = ScreenLoopProtocol.DEFAULT_PORT,
)
