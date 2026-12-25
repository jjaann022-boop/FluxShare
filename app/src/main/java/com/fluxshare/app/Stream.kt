package com.fluxshare.app

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/*
 * One file over the channel, resumable. The receiver says how much it already has
 * and the hash of it; the sender continues only if its own file starts the same way.
 */

private fun hex(digest: MessageDigest) = digest.digest().joinToString("") { "%02x".format(it) }

/** Reads exactly [count] bytes, handing them over in blocks of at most CHUNK. */
private fun InputStream.blocks(count: Long, use: (ByteArray, Int) -> Unit) {
    val buf = ByteArray(CHUNK)
    var left = count
    while (left > 0) {
        val want = minOf(left, CHUNK.toLong()).toInt()
        var n = 0
        while (n < want) {
            val got = read(buf, n, want - n)
            if (got < 0) throw IOException("file changed")
            n += got
        }
        use(buf, n)
        left -= n
    }
}

fun sendBody(channel: SecureChannel, size: Long, open: () -> InputStream, progress: (Long) -> Unit) {
    val (offsetText, theirs) = String(channel.receive()).split(" ")
    val offset = offsetText.toLong()
    if (offset < 0 || offset > size) throw IOException("bad offset")
    var stream = open()
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        stream.blocks(offset) { b, n -> digest.update(b, 0, n) }
        var done = offset
        if (hex(digest) == theirs) {
            channel.send("RESUME".toByteArray())
        } else {
            channel.send("RESTART".toByteArray())
            stream.close()
            stream = open()
            done = 0
        }
        progress(done)
        stream.blocks(size - done) { b, n ->
            channel.send(b, n)
            done += n
            progress(done)
        }
    } finally {
        stream.close()
    }
}

/** [existing] reads what was saved before, if anything. [sink] appends to it or starts over. */
fun receiveBody(
    channel: SecureChannel, size: Long, existing: () -> InputStream?,
    sink: (append: Boolean) -> OutputStream, progress: (Long) -> Unit,
) {
    var digest = MessageDigest.getInstance("SHA-256")
    var have = 0L
    existing()?.use { input ->
        val buf = ByteArray(CHUNK)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
            have += n
        }
    }
    if (have > size) {
        have = 0
        digest = MessageDigest.getInstance("SHA-256")
    }
    channel.send("$have ${hex(digest)}".toByteArray())
    val resume = String(channel.receive()) == "RESUME"
    var done = if (resume) have else 0L
    progress(done)
    sink(resume && have > 0).use { out ->
        while (done < size) {
            val data = channel.receive()
            if (data.isEmpty() || data.size > size - done) throw IOException("bad size")
            out.write(data)
            done += data.size
            progress(done)
        }
    }
}
