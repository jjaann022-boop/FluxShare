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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
fun PageHeader(title: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        IconButton(back) { Text(if (rtl) "→" else "←", fontSize = 26.sp) }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Tabs(s: S, selected: Int, onSelect: (Int) -> Unit) {
    val tabs = listOf(
        Triple(R.drawable.i_send, s.send, listOf(Color(0xFF4AA8FF), Color(0xFF1A52E0))),
        Triple(R.drawable.i_receive, s.receive, listOf(Color(0xFF4ADE9B), Color(0xFF059669))),
        Triple(R.drawable.i_folder, s.myFiles, listOf(Color(0xFFFFC14D), Color(0xFFF07A1A))),
    )
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        tabs.forEachIndexed { i, (icon, label, colors) ->
            Surface(
                onClick = { onSelect(i) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = if (i == selected) colors[1].copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(48.dp).background(Brush.linearGradient(colors), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(icon), null, Modifier.size(26.dp), tint = Color.White) }
                    Spacer(Modifier.height(6.dp))
                    Text(label, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun Home(s: S, onTrophies: () -> Unit, onHub: () -> Unit, onText: () -> Unit, onGame: (Int) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(BRAND)
                .drawBehind {
                    drawCircle(Color.White.copy(alpha = 0.10f), size.height * 0.75f, Offset(size.width * 0.92f, 0f))
                    drawCircle(Color.White.copy(alpha = 0.08f), size.height * 0.5f, Offset(size.width * 0.72f, size.height))
                }
                .padding(20.dp),
        ) {
            Text(s.welcome, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(s.tagline, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Button(
                { invite(context, s) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1A52E0)),
            ) { Text(s.invite) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onHub, Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(18.dp)) { Text("📡 " + s.hub, maxLines = 1) }
            FilledTonalButton(onText, Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(18.dp)) { Text("📝 " + s.textShare, maxLines = 1) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.games, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            FilledTonalButton(onTrophies) { Text("🏆 " + s.achievements) }
        }
        gameNames(s).withIndex().filter { it.index != 5 }.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (i, name) ->
                    Card(onClick = { onGame(i) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            GameIcon(i)
                            Spacer(Modifier.height(8.dp))
                            Text(name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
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

private fun openReceived(context: Context, s: S, uri: Uri, name: String, type: String) {
    if (name.endsWith(".fxapk")) {
        thread { installBundle(context, uri) }
        return
    }
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(view) }
        .onFailure { Toast.makeText(context, s.cannotOpen, Toast.LENGTH_SHORT).show() }
}

@Composable
fun MyFiles(s: S) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(s.myFiles, s.history).forEachIndexed { i, label ->
                FilterChip(tab == i, { tab = i }, { Text(label) }, Modifier.weight(1f))
            }
        }
        if (tab == 0) Files(s)
        else HistoryList(s) { entry ->
            val uri = Uri.parse(entry.uri)
            val type = context.contentResolver.getType(uri)
            if (type == null) Toast.makeText(context, s.cannotOpen, Toast.LENGTH_SHORT).show()
            else openReceived(context, s, uri, entry.name, type)
        }
    }
}

@Composable
private fun Files(s: S) {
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
            Card(onClick = { openReceived(context, s, f.uri, f.name, f.type) }, modifier = Modifier.fillMaxWidth()) {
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
