package org.screenloop.player.ui

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.net.Inet4Address
import java.net.NetworkInterface

object QrCodeGenerator {

    fun generateBitmap(content: String, sizePx: Int = 360): Bitmap? {
        return runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        }.getOrNull()
    }

    private data class IpCandidate(
        val address: Inet4Address,
        val interfacePriority: Int,
        val vpnRank: Int,
        val cgnatRank: Int,
        val nonPrivateRank: Int,
    )

    /**
     * Finds the best local IPv4 address (preferring eth0/wlan0) for displaying
     * manual connection and QR info on the TV screen. VPN/CGNAT interfaces are
     * ranked below normal LAN addresses.
     */
    fun getLocalIpv4Address(): String? {
        return runCatching {
            val candidates = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { iface ->
                    val isVpn = isVpnInterface(iface.name)
                    val interfacePriority = when {
                        iface.name.startsWith("eth") -> 0
                        iface.name.startsWith("wlan") -> 1
                        isVpn -> 3
                        else -> 2
                    }
                    iface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                        .map { address ->
                            IpCandidate(
                                address = address,
                                interfacePriority = interfacePriority,
                                vpnRank = if (isVpn) 1 else 0,
                                cgnatRank = if (isCgnat(address)) 1 else 0,
                                nonPrivateRank = if (address.isSiteLocalAddress) 0 else 1,
                            )
                        }
                }
            candidates.minWithOrNull(
                compareBy(
                    { it.vpnRank },
                    { it.cgnatRank },
                    { it.nonPrivateRank },
                    { it.interfacePriority },
                ),
            )?.address?.hostAddress
        }.getOrNull()
    }

    private fun isVpnInterface(name: String): Boolean {
        val lower = name.lowercase()
        return VPN_PREFIXES.any { lower.startsWith(it) || lower.contains(it) }
    }

    private fun isCgnat(address: Inet4Address): Boolean {
        val bytes = address.address
        val first = bytes[0].toInt() and 0xFF
        val second = bytes[1].toInt() and 0xFF
        return first == 100 && second in 64..127
    }

    private val VPN_PREFIXES = listOf(
        "tun",
        "tap",
        "ppp",
        "wg",
        "tailscale",
        "utun",
        "ipsec",
        "vpn",
    )
}
