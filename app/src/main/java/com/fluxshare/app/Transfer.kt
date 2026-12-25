package com.fluxshare.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import javax.net.SocketFactory
import kotlin.concurrent.thread

class Item(val name: String, val size: Long, val icon: ByteArray = ByteArray(0), val open: () -> InputStream)

enum class Phase { WAITING, CONNECTING, CONFIRM, TRANSFER, DONE, FAILED }

private const val MAX_FILES = 200

/** One transfer. UI reads the state; a background thread drives it. */
abstract class Session {
    var phase by mutableStateOf(Phase.WAITING)
        protected set
    var code by mutableStateOf("")
        protected set
    /** Bytes finished for each file, and a small picture of it when there is one. */
    val done = mutableStateListOf<Long>()
    val icons = mutableStateListOf<ByteArray>()
    val progress: Float
        get() = done.sum().toFloat() / files.sumOf { it.second }.coerceAtLeast(1)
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

    open fun savedUri(index: Int): String? = null

    /** True when sending again will continue from where this one stopped. */
    val canResume: Boolean
        get() = done.indices.any { done[it] > 0 && done[it] < files[it].second }

    private fun record(sent: Boolean) {
        val bad = if (stopped) Outcome.CANCELLED else Outcome.FAILED
        if (!isText) files.forEachIndexed { i, (name, size) ->
            val ok = phase == Phase.DONE || (done.getOrElse(i) { 0L } == size && (sent || savedUri(i) != null))
            History.add(Entry(name, size, System.currentTimeMillis(), sent, if (ok) Outcome.DONE else bad, savedUri(i)))
        }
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

class Sender(
    hosts: List<String>, port: Int, private val items: List<Item>,
    private val text: String? = null, factory: SocketFactory = SocketFactory.getDefault(),
) : Session() {
    init {
        phase = Phase.CONNECTING
        isText = text != null
        files = items.map { it.name to it.size }
        done.addAll(items.map { 0L })
        icons.addAll(items.map { it.icon })
        run body@{
            require(text != null || items.size in 1..MAX_FILES)
            var connected: Socket? = null
            var last: Exception = IOException("no address")
            for (host in hosts) {
                val attempt = factory.createSocket().also { socket = it }
                try {
                    attempt.connect(InetSocketAddress(host, port), if (hosts.size > 1) 5_000 else 10_000)
                    connected = attempt
                    break
                } catch (e: IOException) {
                    last = e
                    attempt.close()
                }
            }
            val s = connected ?: throw last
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
            items.forEach {
                channel.send("${it.size}\n${it.name.take(180)}".toByteArray())
                channel.send(it.icon)
            }
            if (String(channel.receive()) != "OK") throw IOException("rejected")
            phase = Phase.TRANSFER
            s.soTimeout = 60_000
            items.forEachIndexed { i, item -> sendBody(channel, item.size, item.open) { done[i] = it } }
            if (String(channel.receive()) != "DONE") throw IOException("not saved")
        }
    }
}

class Receiver(private val context: Context) : Session() {
    private val server = ServerSocket(0)
    val port: Int = server.localPort
    private val uris = mutableStateMapOf<Int, String>()

    /** Unfinished files, so that sending the same one again continues it. */
    private val partials = context.getSharedPreferences("partials", Context.MODE_PRIVATE)

    override fun savedUri(index: Int): String? = uris[index]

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
            val list = List(count) {
                val parts = String(channel.receive()).split("\n", limit = 2)
                val size = parts[0].toLong()
                require(size >= 0)
                icons.add(channel.receive())
                safeName(parts[1]) to size
            }
            done.addAll(list.map { 0L })
            files = list
            val ok = userAccepted()
            channel.send((if (ok) "OK" else "NO").toByteArray())
            if (!ok) throw IOException("rejected")
            phase = Phase.TRANSFER
            s.soTimeout = 60_000
            list.forEachIndexed { i, (name, size) -> save(i, name, size, channel) }
            channel.send("DONE".toByteArray())
        }
    }

    private fun safeName(raw: String): String =
        File(raw.replace('\\', '/')).name
            .filter { it >= ' ' && it !in "\"*:<>?|" }
            .trim().trimStart('.')
            .take(180)
            .ifEmpty { "file" }

    private fun create(name: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/FluxShare")
            put(MediaStore.Downloads.IS_PENDING, 1)
            if (name.endsWith(".apk", true)) {
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            }
        }
        return context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("cannot create file")
    }

    private fun save(index: Int, name: String, size: Long, channel: SecureChannel) {
        val resolver = context.contentResolver
        val key = "$name|$size"
        // an old partial file may have been removed by the system in the meantime
        val old = partials.getString(key, null)?.let(Uri::parse)
            ?.takeIf { runCatching { resolver.openInputStream(it)!!.close() }.isSuccess }
        val uri = old ?: create(name).also { partials.edit().putString(key, it.toString()).apply() }
        // on failure the pending file stays; Android removes it after a few days
        receiveBody(
            channel, size,
            existing = { old?.let { resolver.openInputStream(it) } },
            sink = { append -> resolver.openOutputStream(uri, if (append) "wa" else "wt")!! },
        ) { done[index] = it }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        partials.edit().remove(key).apply()
        uris[index] = uri.toString()
    }

    override fun cancel() {
        super.cancel()
        runCatching { server.close() }
    }
}
