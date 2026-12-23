package com.fluxshare.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.widget.Toast
import java.io.File
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/*
 * Apps installed from a store are often several APK files ("split APKs").
 * They travel as one ".apks" file (a zip) and are installed together.
 */

fun clearBundles(context: Context) {
    File(context.cacheDir, "bundles").deleteRecursively()
}

/** Turns one installed app into a single item ready to send. Call off the main thread. */
fun appItem(context: Context, label: String, files: List<File>): Item {
    val name = label.replace('/', ' ').replace('\\', ' ')
    if (files.size == 1) {
        val apk = files[0]
        return Item("$name.apk", apk.length()) { apk.inputStream() }
    }
    val dir = File(context.cacheDir, "bundles").apply { mkdirs() }
    val bundle = File.createTempFile("app", ".apks", dir)
    ZipOutputStream(bundle.outputStream().buffered()).use { zip ->
        zip.setLevel(Deflater.NO_COMPRESSION) // APKs are already compressed
        for (file in files) {
            zip.putNextEntry(ZipEntry(file.name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    return Item("$name.apks", bundle.length()) { bundle.inputStream() }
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
            ZipInputStream(app.contentResolver.openInputStream(uri)!!.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.name.endsWith(".apk")) continue
                    session.openWrite("part${count++}.apk", 0, -1).use { out ->
                        zip.copyTo(out)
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
