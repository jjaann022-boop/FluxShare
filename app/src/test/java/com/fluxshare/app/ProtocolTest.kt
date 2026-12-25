package com.fluxshare.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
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

    private fun transfer(data: ByteArray, partial: ByteArray): Pair<ByteArray, Long> {
        val server = ServerSocket(0)
        val saved = ByteArrayOutputStream()
        var first = -1L
        val receiver = thread {
            server.accept().use { s ->
                val (input, output) = s.streams()
                val channel = SecureChannel.asReceiver(input, output)
                receiveBody(
                    channel, data.size.toLong(), { ByteArrayInputStream(partial) },
                    { append -> saved.also { if (append) it.write(partial) } },
                ) { if (first < 0) first = it }
                channel.send("DONE".toByteArray())
            }
        }
        Socket("127.0.0.1", server.localPort).use { s ->
            val (input, output) = s.streams()
            val channel = SecureChannel.asSender(input, output)
            sendBody(channel, data.size.toLong(), { ByteArrayInputStream(data) }) {}
            channel.receive()
        }
        receiver.join(5000)
        server.close()
        return saved.toByteArray() to first
    }

    @Test
    fun interruptedFileContinuesFromWhereItStopped() {
        val data = Random.nextBytes(CHUNK * 3 + 17)
        val (result, start) = transfer(data, data.copyOf(CHUNK + 5))
        assertArrayEquals(data, result)
        assertEquals((CHUNK + 5).toLong(), start)
    }

    @Test
    fun differentPartialFileStartsOver() {
        val data = Random.nextBytes(CHUNK * 2)
        val (result, start) = transfer(data, Random.nextBytes(100))
        assertArrayEquals(data, result)
        assertEquals(0L, start)
    }

    @Test
    fun directLinkCodeRoundTrips() {
        val link = parseDirect(directText(DirectLink(4000, listOf("192.168.43.1"), "AndroidShare_1/2", "pass word123")))!!
        assertEquals("AndroidShare_1/2", link.ssid)
        assertEquals("pass word123", link.password)
        assertNull(parseDirect("fluxshare://ap/4000/8.8.8.8/x/password1"))
    }
}
