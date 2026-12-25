package com.fluxshare.app

import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Icon on one side, the bar in the middle, the size and a blue tick on the other. */
@Composable
private fun FileRow(s: S, session: Session, index: Int) {
    val context = LocalContext.current
    val (name, size) = session.files[index]
    val done = session.done.getOrElse(index) { 0L }
    val bytes = session.icons.getOrElse(index) { ByteArray(0) }
    val icon = remember(bytes) {
        if (bytes.isEmpty()) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    val finished = session.phase == Phase.DONE || (size > 0 && done == size)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Image(icon, null, Modifier.size(48.dp))
        else Box(
            Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Text(name.substringAfterLast('.', "").uppercase().take(4), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name.removeSuffix(".fxapk").removeSuffix(".apk"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { if (finished) 1f else done.toFloat() / size.coerceAtLeast(1) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(Formatter.formatShortFileSize(context, size), fontSize = 12.sp)
                if (finished) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(18.dp).background(Color(0xFF1E88FF), CircleShape), contentAlignment = Alignment.Center) {
                        Text("✓", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
        val saved = session.savedUri(index)
        if (saved != null) {
            val app = name.endsWith(".apk", true) || name.endsWith(".fxapk")
            Spacer(Modifier.width(8.dp))
            FilledTonalButton({
                val uri = Uri.parse(saved)
                openReceived(context, s, uri, name, context.contentResolver.getType(uri) ?: "*/*")
            }) { Text(if (app) s.install else s.openFile) }
        }
    }
}

/** Code, progress and result of one connection. */
@Composable
private fun SessionBody(s: S, session: Session) {
    val receiving = session is Receiver
    val view = LocalView.current
    LaunchedEffect(session.phase) {
        if (session.phase == Phase.CONFIRM || session.phase == Phase.DONE) buzz(view)
    }
    when (session.phase) {
        Phase.WAITING, Phase.CONNECTING -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(s.connecting)
        }
        Phase.CONFIRM -> {
            Text("\u200E${session.code}", Modifier.fillMaxWidth(), fontSize = 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(s.codeHint)
            if (session.isText) Text("📝 " + s.textIncoming)
            when {
                session.answered -> Text(s.waitOther)
                receiving && session.files.isEmpty() && !session.isText -> Text(s.waitSender)
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ session.answer(true) }) { Text(if (receiving) s.accept else s.matches) }
                    TextButton({ session.answer(false) }) { Text(s.reject) }
                }
            }
        }
        Phase.TRANSFER -> Text("${s.transferring} ${(session.progress * 100).toInt()}%")
        Phase.DONE -> {
            Text("✓ " + s.success, fontWeight = FontWeight.Bold)
            if (receiving && session.isText) Text(s.textSaved)
        }
        Phase.FAILED -> {
            Text(if (session.stopped) "— " + s.cancelled else "✗ " + s.failed, fontWeight = FontWeight.Bold)
            Text("\u200E${session.error}", fontSize = 12.sp)
            if (session.canResume) Text(s.canResume)
        }
    }
    if (!session.isText) session.files.indices.forEach { FileRow(s, session, it) }
}

@Composable
private fun SessionCard(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/** The scan button in the corner adds another device with the same files. */
@Composable
fun SendPage(s: S, sends: List<Pair<String, Sender>>, onScan: () -> Unit, close: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(s.send, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            FilledTonalIconButton(onScan) { Icon(painterResource(R.drawable.i_scan), s.scan) }
        }
        sends.forEach { (name, sender) ->
            SessionCard {
                Text(if (name.startsWith("📱")) name else "📱 $name", fontWeight = FontWeight.Bold)
                SessionBody(s, sender)
                if (sender.phase != Phase.DONE && sender.phase != Phase.FAILED) {
                    TextButton({ sender.stop() }) { Text(s.cancel) }
                }
            }
        }
        BigButton(s.done, onClick = close)
    }
}

@Composable
fun ReceivePage(s: S, receiver: Receiver, close: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (receiver.phase == Phase.WAITING) {
            Waiting(s, receiver)
            TextButton(close, Modifier.align(Alignment.CenterHorizontally)) { Text(s.cancel) }
        } else {
            SessionCard { SessionBody(s, receiver) }
            if (receiver.phase == Phase.DONE && !receiver.isText) Text(s.savedTo, textAlign = TextAlign.Center)
            val over = receiver.phase == Phase.DONE || receiver.phase == Phase.FAILED
            BigButton(if (over) s.done else s.cancel, onClick = close)
        }
    }
}

@Composable
private fun ColumnScope.Waiting(s: S, receiver: Receiver) {
    val context = LocalContext.current.applicationContext
    val center = Modifier.align(Alignment.CenterHorizontally)
    var direct by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf<DirectLink?>(null) }
    val host = remember(direct) { if (direct) DirectHost(context) else null }
    DisposableEffect(host) {
        host?.start(
            failed = {
                direct = false
                Toast.makeText(context, s.directFailed, Toast.LENGTH_LONG).show()
            },
        ) { ssid, password -> link = DirectLink(receiver.port, localAddresses(), ssid, password) }
        onDispose {
            // the network must stay up once a sender has connected
            if (receiver.phase == Phase.WAITING) host?.stop() else DirectKeeper.hold(host)
            link = null
        }
    }
    DisposableEffect(receiver) {
        DirectKeeper.release()
        val advertiser = Advertiser(context, receiver.port)
        onDispose { advertiser.stop() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) direct = true
        else Toast.makeText(context, s.directFailed, Toast.LENGTH_LONG).show()
    }

    Box(center) { Radar(180) }
    Text(s.waiting, center, fontSize = 20.sp)
    val own = link
    if (direct) {
        if (own == null) CircularProgressIndicator(center)
        else {
            Box(center) { QrCode(directText(own)) }
            Text(s.directHint, center, textAlign = TextAlign.Center)
        }
    } else {
        val addresses = remember { localAddresses() }
        if (addresses.isEmpty()) Text(s.noNetwork, center, textAlign = TextAlign.Center)
        else {
            Box(center) { QrCode(connectLink(addresses.first(), receiver.port)) }
            addresses.forEach { Text("\u200E$it:${receiver.port}", center, fontSize = 18.sp) }
        }
        OutlinedButton({ permission.launch(directPermissions()) }, Modifier.fillMaxWidth()) { Text("⚡ " + s.direct) }
    }
}
