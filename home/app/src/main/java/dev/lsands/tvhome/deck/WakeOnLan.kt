package dev.lsands.tvhome.deck

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface

/** Wakes a sleeping computer with the "magic packet" its network adapter listens for. */
object WakeOnLan {
    private const val PORT = 9

    /** The adapter's address as `AA:BB:CC:DD:EE:FF`, or null if [text] is not one. Separators are optional. */
    fun address(text: String): String? {
        val digits = text.filterNot { it == ':' || it == '-' || it.isWhitespace() }.uppercase()
        if (digits.length != 12 || digits.any { it !in "0123456789ABCDEF" }) return null
        return digits.chunked(2).joinToString(":")
    }

    /** Six bytes of 0xFF, then the adapter's address sixteen times. */
    fun packet(address: String): ByteArray {
        val bytes = address.split(':').map { it.toInt(16).toByte() }.toByteArray()
        val packet = ByteArray(6 + 16 * bytes.size) { 0xFF.toByte() }
        for (i in 0 until 16) bytes.copyInto(packet, 6 + i * bytes.size)
        return packet
    }

    /** Sends it to everything on the home network, a few times, as these packets can get lost. Call off the main thread. */
    fun send(address: String, targets: List<InetAddress> = broadcasts(), port: Int = PORT) {
        val packet = packet(address)
        DatagramSocket().use { socket ->
            socket.broadcast = true
            repeat(3) {
                for (target in targets) {
                    try {
                        socket.send(DatagramPacket(packet, packet.size, target, port))
                    } catch (e: IOException) {
                        // One network that cannot be reached must not stop the others.
                    }
                }
            }
        }
    }

    private fun broadcasts(): List<InetAddress> {
        val own = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.interfaceAddresses }
                .mapNotNull { it.broadcast }
        } catch (e: IOException) {
            emptyList()
        }
        return own + InetAddress.getByName("255.255.255.255")
    }
}
