package com.fluxshare.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

class Item(val name: String, val size: Long, val open: () -> InputStream)

enum class Phase { WAITING, CONNECTING, CONFIRM, TRANSFER, DONE, FAILED }

private const val MAX_FILES = 200

/** One transfer. UI reads the state; a background thread drives it. */
abstract class Session {
    var phase by mutableStateOf(Phase.WAITING)
        protected set
    var code by mutableStateOf("")
        protected set
    var progress by mutableStateOf(0f)
        protected set
    var files by mutableStateOf(listOf<Pair<String, Long>>())
        protected set
    var answered by mutableStateOf(false)
        private set
    /** Where and why it failed, shown to the user so problems can be reported. */
    var error by mutableStateOf("")
        private set

    @Volatile protected var socket: Socket? = null
    private val answers = LinkedBlockingQueue<Boolean>()

    @Volatile var stopped = false
        private set
    var isText by mutableStateOf(false)
        protected set
    protected var saved = 0

    fun answer(ok: Boolean) {
        if (answered) return
        if (!ok) stopped = true
        answered = true
        answers.offer(ok)
    }

    protected fun userAccepted(): Boolean = answers.take()

    /** Cancel asked for by the user, as opposed to the clean-up after a transfer. */
    fun stop() {
        stopped = true
        cancel()
    }

    protected open fun savedUri(index: Int): String? = null

    private fun record(sent: Boolean) {
        val bad = if (stopped) Outcome.CANCELLED else Outcome.FAILED
        if (!isText) files.forEachIndexed { i, (name, size) ->
            val ok = phase == Phase.DONE || i < saved
            History.add(Entry(name, size, System.currentTimeMillis(), sent, if (ok) Outcome.DONE else bad, savedUri(i)))
        }
        Records.check()
    }

    open fun cancel() {
        answers.offer(false)
        runCatching { socket?.close() }
    }

    protected fun run(block: () -> Unit) {
        thread {
            try {
                block()
                phase = Phase.DONE
            } catch (e: Exception) {
                val who = if (this is Sender) "S" else "R"
                error = "$who-${phase.name}: ${e.javaClass.simpleName}: ${e.message.orEmpty().take(160)}"
                phase = Phase.FAILED
            } finally {
                record(this is Sender)
                cancel()
            }
        }
    }
}

class Sender(host: String, port: Int, private val items: List<Item>, private val text: String? = null) : Session() {
    init {
        phase = Phase.CONNECTING
        isText = text != null
        files = items.map { it.name to it.size }
        run body@{
            require(text != null || items.size in 1..MAX_FILES)
            val s = Socket().also { socket = it }
            s.connect(InetSocketAddress(host, port), 10_000)
            s.soTimeout = 180_000
            val channel = SecureChannel.asSender(
                DataInputStream(s.getInputStream().buffered(CHUNK)),
                DataOutputStream(s.getOutputStream().buffered(CHUNK)),
            )
            code = channel.code
            phase = Phase.CONFIRM
            if (!userAccepted()) throw IOException("cancelled")
            if (text != null) {
                // only announce it: the text itself leaves after the receiver accepts
                channel.send("TEXT".toByteArray())
                if (String(channel.receive()) != "OK") throw IOException("rejected")
                phase = Phase.TRANSFER
                channel.send(text.take(MAX_TEXT).toByteArray())
                if (String(channel.receive()) != "DONE") throw IOException("not delivered")
                return@body
            }
            channel.send(items.size.toString().toByteArray())
            items.forEach { channel.send("${it.size}\n${it.name.take(180)}".toByteArray()) }
            if (String(channel.receive()) != "OK") throw IOException("rejected")
            phase = Phase.TRANSFER
            val total = items.sumOf { it.size }.coerceAtLeast(1)
            var sent = 0L
            val buf = ByteArray(CHUNK)
            for (item in items) {
                var left = item.size
                item.open().use { stream ->
                    while (left > 0) {
                        // fill the whole block before sending it
                        val want = minOf(left, CHUNK.toLong()).toInt()
                        var n = 0
                        while (n < want) {
                            val got = stream.read(buf, n, want - n)
                            if (got < 0) throw IOException("file changed")
                            n += got
                        }
                        channel.send(buf, n)
                        left -= n
                        sent += n
                        progress = sent.toFloat() / total
                    }
                }
            }
            if (String(channel.receive()) != "DONE") throw IOException("not saved")
        }
    }
}

class Receiver(private val context: Context) : Session() {
    private val server = ServerSocket(0)
    val port: Int = server.localPort
    private val uris = mutableListOf<String>()

    override fun savedUri(index: Int): String? = uris.getOrNull(index)

    init {
        run body@{
            val s = server.accept().also { socket = it }
            server.close() // one connection per session
            s.soTimeout = 180_000
            phase = Phase.CONNECTING
            val channel = SecureChannel.asReceiver(
                DataInputStream(s.getInputStream().buffered(CHUNK)),
                DataOutputStream(s.getOutputStream().buffered(CHUNK)),
            )
            code = channel.code
            phase = Phase.CONFIRM
            val header = String(channel.receive())
            if (header == "TEXT") {
                isText = true
                files = listOf("📝" to 0L)
                val yes = userAccepted()
                channel.send((if (yes) "OK" else "NO").toByteArray())
                if (!yes) throw IOException("rejected")
                phase = Phase.TRANSFER
                Clips.add(String(channel.receive()).take(MAX_TEXT))
                channel.send("DONE".toByteArray())
                return@body
            }
            val count = header.toInt()
            require(count in 1..MAX_FILES)
            files = List(count) {
                val parts = String(channel.receive()).split("\n", limit = 2)
                val size = parts[0].toLong()
                require(size >= 0)
                safeName(parts[1]) to size
            }
            val ok = userAccepted()
            channel.send((if (ok) "OK" else "NO").toByteArray())
            if (!ok) throw IOException("rejected")
            phase = Phase.TRANSFER
            val total = files.sumOf { it.second }.coerceAtLeast(1)
            var got = 0L
            for ((name, size) in files) {
                save(name, size, channel) { n ->
                    got += n
                    progress = got.toFloat() / total
                }
            }
            channel.send("DONE".toByteArray())
        }
    }

    private fun safeName(raw: String): String =
        File(raw.replace('\\', '/')).name
            .filter { it >= ' ' && it !in "\"*:<>?|" }
            .trim().trimStart('.')
            .take(180)
            .ifEmpty { "file" }

    private fun save(name: String, size: Long, channel: SecureChannel, onBytes: (Int) -> Unit) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/FluxShare")
            put(MediaStore.Downloads.IS_PENDING, 1)
            if (name.endsWith(".apk", true)) {
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            }
        }
        val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("cannot create file")
        try {
            resolver.openOutputStream(uri)!!.use { out ->
                var left = size
                while (left > 0) {
                    val data = channel.receive()
                    if (data.isEmpty() || data.size > left) throw IOException("bad size")
                    out.write(data)
                    left -= data.size
                    onBytes(data.size)
                }
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            uris += uri.toString()
            saved++
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    override fun cancel() {
        super.cancel()
        runCatching { server.close() }
    }
}
