package com.fluxshare.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.widget.Toast
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.util.Enumeration

/*
 * Apps installed from a store are often several APK files ("split APKs").
 * They travel as one ".fxapk" file, built on the fly while sending, so there is
 * no preparation step: for each APK, its name, its length, then its bytes.
 */

/** Turns one installed app into a single item ready to send. Reads nothing yet. */
fun appItem(label: String, files: List<File>, icon: ByteArray): Item {
    val name = label.replace('/', ' ').replace('\\', ' ')
    if (files.size == 1) {
        val apk = files[0]
        return Item("$name.apk", apk.length(), icon) { apk.inputStream() }
    }
    val parts = files.map { file ->
        val header = ByteArrayOutputStream()
        DataOutputStream(header).apply {
            writeUTF(file.name)
            writeLong(file.length())
        }
        header.toByteArray() to file
    }
    val total = parts.sumOf { (header, file) -> header.size + file.length() }
    return Item("$name.fxapk", total, icon) {
        val streams = parts.asSequence().flatMap { (header, file) ->
            sequence<InputStream> {
                yield(ByteArrayInputStream(header))
                yield(file.inputStream())
            }
        }.iterator()
        SequenceInputStream(object : Enumeration<InputStream> {
            override fun hasMoreElements() = streams.hasNext()
            override fun nextElement() = streams.next()
        })
    }
}

/** Hands every APK in the bundle to the system installer, which asks the user first. */
fun installBundle(context: Context, uri: Uri) {
    val app = context.applicationContext
    val installer = app.packageManager.packageInstaller
    var id = -1
    try {
        id = installer.createSession(
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL),
        )
        installer.openSession(id).use { session ->
            var count = 0
            DataInputStream(app.contentResolver.openInputStream(uri)!!.buffered(CHUNK)).use { input ->
                val buf = ByteArray(CHUNK)
                while (true) {
                    val first = input.read()
                    if (first < 0) break
                    // the name was written with writeUTF: a two byte length, then the text
                    val name = ByteArray((first shl 8) or input.readUnsignedByte())
                    input.readFully(name)
                    var left = input.readLong()
                    session.openWrite("part${count++}.apk", 0, left).use { out ->
                        while (left > 0) {
                            val n = input.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
                            if (n < 0) throw IOException("cut short")
                            out.write(buf, 0, n)
                            left -= n
                        }
                        session.fsync(out)
                    }
                }
            }
            require(count > 0)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val result = PendingIntent.getBroadcast(app, id, Intent(app, InstallReceiver::class.java), flags)
            session.commit(result.intentSender)
        }
    } catch (e: Exception) {
        if (id >= 0) runCatching { installer.abandonSession(id) }
        app.mainExecutor.execute {
            Toast.makeText(app, S(Config.lang).installFailed, Toast.LENGTH_LONG).show()
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                Config.load(context.getSharedPreferences("prefs", Context.MODE_PRIVATE))
                val why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                Toast.makeText(context, "${S(Config.lang).installFailed}\n$why", Toast.LENGTH_LONG).show()
            }
        }
    }
}
