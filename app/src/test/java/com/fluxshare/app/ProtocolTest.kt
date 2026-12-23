package com.fluxshare.app

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun Socket.streams() =
    DataInputStream(getInputStream().buffered()) to DataOutputStream(getOutputStream().buffered())

class ProtocolTest {
    @Test
    fun encryptedChannelMovesDataBothWays() {
        val server = ServerSocket(0)
        val payload = Random.nextBytes(CHUNK)
        var receiverCode = ""
        var got = ByteArray(0)
        val receiver = thread {
            server.accept().use { s ->
                val (input, output) = s.streams()
                val channel = SecureChannel.asReceiver(input, output)
                receiverCode = channel.code
                got = channel.receive()
                channel.send("DONE".toByteArray())
            }
        }
        Socket("127.0.0.1", server.localPort).use { s ->
            val (input, output) = s.streams()
            val channel = SecureChannel.asSender(input, output)
            channel.send(payload)
            assertEquals("DONE", String(channel.receive()))
            receiver.join(5000)
            assertEquals(channel.code, receiverCode)
        }
        server.close()
        assertArrayEquals(payload, got)
    }

    @Test
    fun onlyLocalAddressesAreAcceptedFromQr() {
        assertEquals("192.168.1.5" to 4000, parseConnectLink(connectLink("192.168.1.5", 4000)))
        assertNull(parseConnectLink(connectLink("8.8.8.8", 80)))
        assertNull(parseConnectLink("https://example.com"))
        assertNull(parseConnectLink("fluxshare://connect/192.168.1.5:999999"))
    }
}
