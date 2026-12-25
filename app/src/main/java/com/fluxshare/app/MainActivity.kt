package com.fluxshare.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream
import javax.net.SocketFactory
import android.widget.Toast
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.concurrent.thread

private enum class Screen { HOME, SEND, APPS, RECEIVE, FILES, SETTINGS, HUB, TEXT }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        Config.load(prefs)
        History.load(prefs)
        setContent { App() }
    }
}

@Composable
private fun App() {
    val dark = if (Config.theme == 0) isSystemInDarkTheme() else Config.theme >= 2
    val s = remember(Config.lang) { S(Config.lang) }
    val accent = ACCENTS.getOrElse(Config.accent) { ACCENTS[0] }
    val main = if (dark) accent.first else accent.second
    val page = if (Config.theme == 3) Color.Black else if (dark) Color(0xFF0F1218) else Color(0xFFF8FAFF)
    val soft = main.copy(alpha = if (dark) 0.14f else 0.07f).compositeOver(page)
    val tint = main.copy(alpha = if (dark) 0.28f else 0.18f).compositeOver(page)
    val base = if (dark) darkColorScheme(primary = main, onPrimary = Color(0xFF07101F))
    else lightColorScheme(primary = main)
    val colors = base.copy(
        background = page, surface = page, surfaceVariant = soft, surfaceContainerHighest = soft,
        surfaceContainerLow = soft, primaryContainer = tint, secondaryContainer = tint,
        onPrimaryContainer = base.onSurface, onSecondaryContainer = base.onSurface,
    )
    // the status bar matches the top of the page gradient
    val top = main.copy(alpha = 0.10f).compositeOver(page)
    val direction = if (s.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val activity = LocalContext.current as ComponentActivity
    SideEffect {
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility =
            if (dark) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        activity.window.statusBarColor = top.toArgb()
        @Suppress("DEPRECATION")
        activity.window.navigationBarColor = page.toArgb()
        if (Config.keepOn) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    var splash by remember { mutableStateOf(Config.intro) }
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(colorScheme = colors) {
            Surface(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to top, 0.45f to page))) {
                    Main(s)
                }
                if (splash) Splash { splash = false }
            }
        }
    }
}

@Composable
fun Logo(size: Int) {
    Image(painterResource(R.drawable.app_icon), null, Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)))
}

@Composable
fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().height(56.dp), enabled = enabled, shape = RoundedCornerShape(18.dp)) {
        Text(text, fontSize = 18.sp)
    }
}

@Composable
private fun Main(s: S) {
    var screen by remember { mutableStateOf(Screen.HOME) }
    var items by remember { mutableStateOf(listOf<Item>()) }
    var session by remember { mutableStateOf<Receiver?>(null) }
    var sends by remember { mutableStateOf(listOf<Pair<String, Sender>>()) }
    var outgoingText by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val app = context.applicationContext
    val direct = remember { DirectClient(app) }
    DisposableEffect(Unit) { onDispose { direct.leave() } }

    fun add(name: String, hosts: List<String>, port: Int, factory: SocketFactory = SocketFactory.getDefault()) {
        val text = outgoingText
        sends = sends + (name to Sender(hosts, port, if (text == null) items else emptyList(), text, factory))
    }
    fun send(name: String, host: String, port: Int) {
        outgoingText = null
        add(name, listOf(host), port)
    }
    fun sendText(host: String, port: Int, text: String) {
        outgoingText = text
        add(host, listOf(host), port)
    }

    // handles both kinds of code: same network, or the receiver's own network
    fun scanned(code: String) {
        val number = "📱 ${sends.size + 1}"
        val near = parseConnectLink(code)
        val own = parseDirect(code)
        when {
            near != null -> add(number, listOf(near.first), near.second)
            own == null -> Toast.makeText(context, s.badQr, Toast.LENGTH_LONG).show()
            // joining another network would cut a transfer that is still running
            sends.any { it.second.phase != Phase.DONE && it.second.phase != Phase.FAILED } && direct.ssid != null && direct.ssid != own.ssid ->
                Toast.makeText(context, s.waitCurrent, Toast.LENGTH_LONG).show()
            else -> {
                Toast.makeText(context, s.connecting, Toast.LENGTH_SHORT).show()
                direct.join(own, failed = { Toast.makeText(context, s.directFailed, Toast.LENGTH_LONG).show() }) { factory ->
                    add(number, own.hosts, own.port, factory)
                }
            }
        }
    }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let(::scanned) }
    fun scan() = scanner.launch(
        ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setBeepEnabled(false).setOrientationLocked(false).setPrompt(s.scan),
    )

    fun open(target: Screen) {
        sends.forEach { it.second.stop() }
        sends = emptyList()
        outgoingText = null
        direct.leave()
        session?.stop()
        DirectKeeper.release()
        session = null
        screen = target
    }
    fun leave() {
        if (session != null || sends.isNotEmpty()) {
            items = emptyList()
            open(Screen.HOME)
        } else {
            screen = if (screen == Screen.APPS) Screen.SEND else Screen.HOME
        }
    }
    BackHandler(screen != Screen.HOME || session != null || sends.isNotEmpty()) { leave() }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (screen == Screen.SETTINGS || screen == Screen.HUB || screen == Screen.TEXT) {
            val title = when (screen) {
                Screen.SETTINGS -> s.settings
                Screen.HUB -> s.hub
                else -> s.textShare
            }
            PageHeader(title) { leave() }
        } else {
            TopBar(s, onHome = { open(Screen.HOME) }, onInvite = { invite(context, s) }, onSettings = { open(Screen.SETTINGS) })
            Tabs(
                s,
                selected = when (screen) {
                    Screen.SEND, Screen.APPS -> 0
                    Screen.RECEIVE -> 1
                    Screen.FILES -> 2
                    else -> -1
                },
            ) { i ->
                val target = listOf(Screen.SEND, Screen.RECEIVE, Screen.FILES)[i]
                if (screen != target) open(target)
            }
        }
        Spacer(Modifier.height(12.dp))
        // a short fade-and-rise whenever the page changes
        val appear = remember { Animatable(1f) }
        LaunchedEffect(screen, session, sends.isEmpty()) {
            appear.snapTo(0f)
            appear.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        val receiving = session
        Column(
            Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 40f
            },
        ) {
            if (sends.isNotEmpty()) {
                SendPage(s, sends, onScan = ::scan, close = ::leave)
            } else if (receiving != null) {
                ReceivePage(s, receiving) { leave() }
            } else when (screen) {
                Screen.HOME -> Home(s, { screen = Screen.HUB }, { screen = Screen.TEXT })
                Screen.SEND -> Send(
                    s, items, { items = it }, { screen = Screen.APPS }, onScan = ::scan,
                    connectMany = { targets -> targets.forEach { (name, t) -> send(name, t.first, t.second) } },
                    connect = ::send,
                )
                Screen.HUB -> NearbyHub(
                    s,
                    sendFiles = { host, port ->
                        // with nothing picked yet, go and pick first
                        if (items.isEmpty()) screen = Screen.SEND else send(host, host, port)
                    },
                    sendText = ::sendText,
                    receive = { screen = Screen.RECEIVE },
                    writeText = { screen = Screen.TEXT },
                )
                Screen.TEXT -> TextShare(s, ::sendText)
                Screen.APPS -> Apps(s) { items = items + it; screen = Screen.SEND }
                Screen.RECEIVE -> LaunchedEffect(Unit) { session = Receiver(app) }
                Screen.FILES -> MyFiles(s)
                Screen.SETTINGS -> SettingsPage(s)
            }
        }
    }
}

private fun fileItem(context: Context, uri: Uri): Item? {
    val resolver = context.contentResolver
    return runCatching {
        var name = "file"
        var size = -1L
        resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val z = c.getColumnIndex(OpenableColumns.SIZE)
                if (n >= 0) name = c.getString(n) ?: name
                if (z >= 0 && !c.isNull(z)) size = c.getLong(z)
            }
        }
        if (size < 0) size = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        if (size < 0) null else Item(name, size) { resolver.openInputStream(uri)!! }
    }.getOrNull()
}

@Composable
private fun ColumnScope.Send(
    s: S, items: List<Item>, onItems: (List<Item>) -> Unit,
    pickApps: () -> Unit, onScan: () -> Unit,
    connectMany: (List<Pair<String, Pair<String, Int>>>) -> Unit,
    connect: (String, String, Int) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        onItems(items + uris.mapNotNull { fileItem(context, it) })
    }
    val browser = remember { Browser(context) }
    DisposableEffect(Unit) { onDispose { browser.stop() } }
    var address by remember { mutableStateOf("") }
    var marked by remember { mutableStateOf(setOf<String>()) }
    val ready = items.size in 1..200
    val manual = address.trim().split(":")
    val port = manual.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..65535 }

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BigButton(s.pickFiles) { picker.launch(arrayOf("*/*")) }
        BigButton(s.pickApps, onClick = pickApps)
        if (items.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val total = Formatter.formatShortFileSize(context, items.sumOf { it.size })
                Text("${s.selected}: ${items.size} ($total)", Modifier.weight(1f))
                TextButton({ onItems(emptyList()) }) { Text(s.clear) }
            }
        }
        BigButton(s.scan, enabled = ready, onClick = onScan)
        Text(s.nearby, fontWeight = FontWeight.Bold)
        if (browser.peers.isEmpty()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Radar(150) }
            Text(s.searching, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        browser.peers.forEach { (name, target) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (browser.peers.size > 1) {
                    Checkbox(name in marked, { marked = if (it) marked + name else marked - name })
                }
                OutlinedButton({ connect(name, target.first, target.second) }, Modifier.weight(1f), enabled = ready) {
                    Text(name)
                }
            }
        }
        val targets = browser.peers.filterKeys { it in marked }.toList()
        if (targets.size > 1) {
            BigButton("${s.sendTo} (${targets.size})", enabled = ready) { connectMany(targets) }
        }
        Text(s.manual)
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), placeholder = { Text("192.168.1.5:40000") }, singleLine = true)
        BigButton(s.connect, enabled = ready && port != null) { connect(manual[0], manual[0], port!!) }
    }
}

private class AppInfo(val label: String, val files: List<File>, val icon: ImageBitmap) {
    val size = files.sumOf { it.length() }
}

private fun ImageBitmap.png(): ByteArray {
    val out = ByteArrayOutputStream()
    Bitmap.createScaledBitmap(asAndroidBitmap(), 96, 96, true).compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

private var appCache: Pair<Boolean, List<AppInfo>>? = null

private fun Drawable.render(): ImageBitmap {
    val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, 144, 144)
    draw(Canvas(bitmap))
    return bitmap.asImageBitmap()
}

@Composable
private fun ColumnScope.Apps(s: S, onPick: (List<Item>) -> Unit) {
    val context = LocalContext.current.applicationContext
    var apps by remember { mutableStateOf(appCache?.takeIf { it.first == Config.systemApps }?.second) }
    var chosen by remember { mutableStateOf(setOf<AppInfo>()) }
    LaunchedEffect(Unit) {
        val showSystem = Config.systemApps
        thread {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            apps = pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { showSystem || it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 }
                .map {
                    val files = listOf(it.sourceDir) + it.splitSourceDirs.orEmpty().toList()
                    AppInfo(it.loadLabel(pm).toString(), files.map(::File), it.loadIcon(pm).render())
                }
                .sortedBy { it.label.lowercase() }
                .also { appCache = showSystem to it }
        }
    }
    val list = apps
    if (list == null) {
        Text(s.loading)
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(Config.columns),
        Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(list) { app ->
            val on = app in chosen
            val scale by animateFloatAsState(if (on) 0.86f else 1f, spring(dampingRatio = 0.5f), label = "pick")
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { chosen = if (app in chosen) chosen - app else chosen + app }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Image(app.icon, null, Modifier.size(54.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                    if (on) {
                        Box(
                            Modifier.align(Alignment.TopEnd).size(20.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("✓", color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(app.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(Formatter.formatShortFileSize(context, app.size), fontSize = 10.sp)
            }
        }
    }
    BigButton(s.done) { onPick(chosen.map { appItem(it.label, it.files, it.icon.png()) }) }
}
