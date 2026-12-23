package com.fluxshare.app

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import java.io.File
import kotlin.concurrent.thread

private val BRAND = Brush.linearGradient(listOf(Color(0xFF4AA8FF), Color(0xFF1A52E0)))

/** Animated opening shown on every launch. Tap to skip. */
@Composable
fun Splash(s: S, onDone: () -> Unit) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        delay(700)
        onDone()
    }
    Column(
        Modifier.fillMaxSize().background(BRAND).clickable { onDone() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.graphicsLayer {
            val v = anim.value
            scaleX = 0.4f + 0.6f * v
            scaleY = 0.4f + 0.6f * v
            rotationZ = -180f * (1f - v)
            alpha = v
        }) { Logo(150) }
        Spacer(Modifier.height(24.dp))
        Column(
            Modifier.graphicsLayer { alpha = anim.value; translationY = 80f * (1f - anim.value) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("FluxShare", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Text(s.tagline, color = Color.White, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun TopBar(s: S, onHome: () -> Unit, onInvite: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clickable(onClick = onHome), verticalAlignment = Alignment.CenterVertically) {
            Logo(36)
            Spacer(Modifier.width(10.dp))
            Text("FluxShare", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onInvite) { Icon(painterResource(R.drawable.i_invite), s.invite) }
        IconButton(onSettings) { Icon(painterResource(R.drawable.i_settings), s.settings) }
    }
}

@Composable
fun Tabs(s: S, selected: Int, onSelect: (Int) -> Unit) {
    val tabs = listOf(
        R.drawable.i_send to s.send,
        R.drawable.i_receive to s.receive,
        R.drawable.i_folder to s.myFiles,
    )
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        tabs.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Surface(
                onClick = { onSelect(i) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(icon), null, Modifier.size(28.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(label, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun Home(s: S, onGame: (Int) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(BRAND).padding(24.dp)) {
            Text(s.intro[0].first, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(s.tagline, color = Color.White)
            Spacer(Modifier.height(16.dp))
            Button(
                { invite(context, s) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1A52E0)),
            ) { Text(s.invite) }
        }
        Text(s.games, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("❌⭕" to s.xo, "🧠" to s.memory, "🔢" to "2048").forEachIndexed { i, (art, name) ->
                Card(onClick = { onGame(i) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(art, fontSize = 28.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(name, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun send(context: Context, uri: Uri, type: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, title))
}

/** Shares this app's own APK through the system sheet (Bluetooth, Quick Share...). */
fun invite(context: Context, s: S) {
    thread {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val apk = File(dir, "FluxShare.apk")
        File(context.applicationInfo.sourceDir).copyTo(apk, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "com.fluxshare.app.files", apk)
        context.mainExecutor.execute {
            send(context, uri, "application/vnd.android.package-archive", s.inviteHint)
        }
    }
}

private class Received(val uri: Uri, val name: String, val size: Long, val type: String)

private fun received(context: Context): List<Received> {
    val columns = arrayOf(
        MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME,
        MediaStore.Downloads.SIZE, MediaStore.Downloads.MIME_TYPE,
    )
    val list = mutableListOf<Received>()
    context.contentResolver.query(
        MediaStore.Downloads.EXTERNAL_CONTENT_URI, columns,
        "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?", arrayOf("Download/FluxShare%"),
        "${MediaStore.Downloads.DATE_ADDED} DESC",
    )?.use { c ->
        while (c.moveToNext()) {
            val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0))
            list += Received(uri, c.getString(1) ?: "file", c.getLong(2), c.getString(3) ?: "*/*")
        }
    }
    return list
}

@Composable
fun MyFiles(s: S) {
    val context = LocalContext.current
    val files = remember { received(context) }
    if (files.isEmpty()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("📂", fontSize = 56.sp)
            Text(s.noFiles)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(files) { f ->
            Card(
                onClick = {
                    val view = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(f.uri, f.type)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runCatching { context.startActivity(view) }
                        .onFailure { Toast.makeText(context, s.cannotOpen, Toast.LENGTH_SHORT).show() }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Formatter.formatShortFileSize(context, f.size), fontSize = 12.sp)
                    }
                    TextButton({ send(context, f.uri, f.type, s.share) }) { Text(s.share) }
                }
            }
        }
    }
}
