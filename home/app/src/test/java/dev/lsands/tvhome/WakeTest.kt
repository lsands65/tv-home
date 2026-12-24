package dev.lsands.tvhome

import dev.lsands.tvhome.deck.WakeOnLan
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class WakeTest {
    @Test
    fun addressesAreTidied() {
        assertEquals("AA:BB:CC:00:11:22", WakeOnLan.address(" aa-bb-cc-00-11-22 "))
        assertEquals("AA:BB:CC:00:11:22", WakeOnLan.address("aabbcc001122"))
        assertNull(WakeOnLan.address("aa:bb:cc:00:11"))
        assertNull(WakeOnLan.address("aa:bb:cc:00:11:gg"))
        assertNull(WakeOnLan.address(""))
    }

    @Test
    fun theSignalArrivesWhole() {
        val here = InetAddress.getByName("127.0.0.1")
        DatagramSocket(0, here).use { listener ->
            listener.soTimeout = 5000
            WakeOnLan.send("01:02:03:04:05:FF", listOf(here), listener.localPort)
            val got = DatagramPacket(ByteArray(200), 200)
            listener.receive(got)
            val mac = byteArrayOf(1, 2, 3, 4, 5, -1)
            val expected = ByteArray(6) { -1 } + (1..16).flatMap { mac.toList() }.toByteArray()
            assertArrayEquals(expected, got.data.copyOf(got.length))
        }
    }
}
