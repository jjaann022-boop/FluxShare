package com.fluxshare.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val MAX_TEXT = 20_000

/** Texts received from other phones. Kept in memory only, gone when the app closes. */
object Clips {
    var received by mutableStateOf(listOf<String>())
        private set

    @Synchronized
    fun add(text: String) {
        received = (listOf(text) + received).take(20)
    }
}

/** Devices waiting to receive, each with quick actions. */
@Composable
fun NearbyHub(
    s: S, sendFiles: (String, Int) -> Unit, sendText: (String, Int, String) -> Unit,
    receive: () -> Unit, writeText: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val browser = remember { Browser(context) }
    DisposableEffect(Unit) { onDispose { browser.stop() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BigButton(s.receive, onClick = receive)
        OutlinedButton(writeText, Modifier.fillMaxWidth()) { Text(s.textShare) }
        if (browser.peers.isEmpty()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Radar(180) }
            Text(s.searching)
        }
        browser.peers.forEach { (name, target) ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("📱  $name", fontWeight = FontWeight.Bold)
                    Text("● " + s.ready, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    Button({ sendFiles(target.first, target.second) }, Modifier.fillMaxWidth()) { Text(s.sendFiles) }
                    OutlinedButton(
                        { readClipboard(context)?.let { sendText(target.first, target.second, it) } },
                        Modifier.fillMaxWidth(),
                    ) { Text(s.sendClipboard) }
                }
            }
        }
    }
}

/** Reads the clipboard only when the user taps a button, never in the background. */
private fun readClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return manager.primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)?.text?.toString()?.take(MAX_TEXT)?.ifBlank { null }
}

private fun copy(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("FluxShare", text))
}

@Composable
fun TextShare(s: S, send: (String, Int, String) -> Unit) {
    val context = LocalContext.current
    val browser = remember { Browser(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { browser.stop() } }
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(text, { text = it.take(MAX_TEXT) }, Modifier.fillMaxWidth(), placeholder = { Text(s.writeHere) }, minLines = 3, maxLines = 8)
        OutlinedButton({ readClipboard(context)?.let { text = it } }) { Text(s.paste) }
        Text(s.nearby, fontWeight = FontWeight.Bold)
        if (browser.peers.isEmpty()) Text(s.searching)
        browser.peers.forEach { (name, target) ->
            Button({ send(target.first, target.second, text) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank()) {
                Text("${s.send}: $name")
            }
        }
        if (Clips.received.isNotEmpty()) Text(s.receivedFilter, fontWeight = FontWeight.Bold)
        Clips.received.forEach { clip ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(clip, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    TextButton({ copy(context, clip) }) { Text(s.copy) }
                }
            }
        }
    }
}

/** One card per recipient, each with its own code, progress and result. */
@Composable
fun GroupTransfer(s: S, group: List<Pair<String, Sender>>, close: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        group.firstOrNull()?.second?.files?.let { files ->
            Text("${s.selected}: ${files.size} (${Formatter.formatShortFileSize(context, files.sumOf { it.second })})")
        }
        group.forEach { (name, sender) ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("📱  $name", fontWeight = FontWeight.Bold)
                    when (sender.phase) {
                        Phase.WAITING, Phase.CONNECTING -> Text(s.connecting)
                        Phase.CONFIRM -> {
                            Text("\u200E${sender.code}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                            if (sender.answered) Text(s.waitOther)
                            else {
                                Text(s.codeHint)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button({ sender.answer(true) }) { Text(s.matches) }
                                    TextButton({ sender.answer(false) }) { Text(s.reject) }
                                }
                            }
                        }
                        Phase.TRANSFER -> {
                            LinearProgressIndicator(progress = { sender.progress }, modifier = Modifier.fillMaxWidth())
                            Text("${(sender.progress * 100).toInt()}%")
                        }
                        Phase.DONE -> Text("✓ " + s.success)
                        Phase.FAILED -> {
                            Text(if (sender.stopped) "— " + s.cancelled else "✗ " + s.failed)
                            Text("\u200E${sender.error}", fontSize = 12.sp)
                        }
                    }
                    if (sender.phase != Phase.DONE && sender.phase != Phase.FAILED) {
                        TextButton({ sender.stop() }) { Text(s.cancel) }
                    }
                }
            }
        }
        BigButton(s.done, onClick = close)
    }
}
