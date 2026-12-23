package com.fluxshare.app

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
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
import java.util.Locale
import kotlin.concurrent.thread

private enum class Screen { HOME, SEND, APPS, RECEIVE, FILES, SETTINGS, XO, MEMORY, G2048 }

private val ICONS = listOf(
    "Blue" to (Color(0xFF6CC0FF) to Color(0xFF1A52E0)),
    "Dark" to (Color(0xFF3A4254) to Color(0xFF0D1017)),
    "Green" to (Color(0xFF4ADE9B) to Color(0xFF047857)),
    "Purple" to (Color(0xFFC084FC) to Color(0xFF6D28D9)),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        setContent { App(prefs) }
    }
}

@Composable
private fun App(prefs: SharedPreferences) {
    var theme by remember { mutableStateOf(prefs.getInt("theme", 0)) }
    var lang by remember {
        mutableStateOf(prefs.getString("lang", null) ?: if (Locale.getDefault().language == "ar") "ar" else "en")
    }
    var introDone by remember { mutableStateOf(prefs.getBoolean("intro", false)) }
    val dark = if (theme == 0) isSystemInDarkTheme() else theme == 2
    val s = remember(lang) { S(lang == "ar") }
    val colors = if (dark) darkColorScheme(primary = Color(0xFF7CB8FF)) else lightColorScheme(primary = Color(0xFF1F5FE6))
    val direction = if (s.ar) LayoutDirection.Rtl else LayoutDirection.Ltr

    val activity = LocalContext.current as ComponentActivity
    SideEffect {
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility =
            if (dark) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        activity.window.statusBarColor = if (dark) 0xFF121212.toInt() else 0xFFFFFFFF.toInt()
    }

    var splash by remember { mutableStateOf(true) }
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(colorScheme = colors) {
            Surface(Modifier.fillMaxSize()) {
                if (splash) {
                    Splash(s) { splash = false }
                } else if (!introDone) {
                    Intro(s) {
                        prefs.edit().putBoolean("intro", true).apply()
                        introDone = true
                    }
                } else {
                    Main(
                        s, theme, lang,
                        onTheme = { theme = it; prefs.edit().putInt("theme", it).apply() },
                        onLang = { lang = it; prefs.edit().putString("lang", it).apply() },
                        prefs = prefs,
                        onReplay = { introDone = false; splash = true },
                    )
                }
            }
        }
    }
}

@Composable
fun Logo(size: Int, icon: String = "Blue") {
    val (a, b) = ICONS.first { it.first == icon }.second
    val art = when (icon) {
        "Dark" -> R.drawable.ic_plane
        "Green" -> R.drawable.ic_orbit
        "Purple" -> R.drawable.ic_bolt
        else -> R.drawable.ic_fg
    }
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp))
            .background(Brush.linearGradient(listOf(a, b))),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(art), null, Modifier.requiredSize((size * 1.4f).dp))
    }
}

@Composable
private fun Intro(s: S, onDone: () -> Unit) {
    var page by remember { mutableStateOf(0) }
    val (title, body) = s.intro[page]
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Logo(128)
        Spacer(Modifier.height(32.dp))
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(body, textAlign = TextAlign.Center)
        Spacer(Modifier.height(40.dp))
        BigButton(if (page == s.intro.lastIndex) s.start else s.next) {
            if (page == s.intro.lastIndex) onDone() else page++
        }
    }
}

@Composable
fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().height(56.dp), enabled = enabled, shape = RoundedCornerShape(18.dp)) { Text(text, fontSize = 18.sp) }
}

@Composable
private fun Main(
    s: S, theme: Int, lang: String,
    onTheme: (Int) -> Unit, onLang: (String) -> Unit, prefs: SharedPreferences, onReplay: () -> Unit,
) {
    var screen by remember { mutableStateOf(Screen.HOME) }
    var items by remember { mutableStateOf(listOf<Item>()) }
    var session by remember { mutableStateOf<Session?>(null) }

    fun leave() {
        val current = session
        when {
            current != null -> { current.cancel(); session = null; items = emptyList(); screen = Screen.HOME }
            screen == Screen.APPS -> screen = Screen.SEND
            else -> screen = Screen.HOME
        }
    }
    BackHandler(screen != Screen.HOME || session != null) { leave() }

    fun open(target: Screen) {
        session?.cancel()
        session = null
        screen = target
    }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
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
        Spacer(Modifier.height(12.dp))
        val current = session
        if (current != null) {
            Transfer(s, current) { leave() }
        } else when (screen) {
            Screen.HOME -> Home(s) { game ->
                screen = listOf(Screen.XO, Screen.MEMORY, Screen.G2048)[game]
            }
            Screen.SEND -> Send(s, items, { items = it }, { screen = Screen.APPS }) { host, port ->
                session = Sender(host, port, items)
            }
            Screen.APPS -> Apps(s) { items = items + it; screen = Screen.SEND }
            Screen.RECEIVE -> {
                val app = context.applicationContext
                LaunchedEffect(Unit) { session = Receiver(app) }
            }
            Screen.FILES -> MyFiles(s)
            Screen.SETTINGS -> Settings(s, theme, lang, onTheme, onLang, prefs, onReplay)
            Screen.XO -> TicTacToe(s)
            Screen.MEMORY -> Memory(s)
            Screen.G2048 -> Game2048(s)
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
    pickApps: () -> Unit, connect: (String, Int) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        onItems(items + uris.mapNotNull { fileItem(context, it) })
    }
    val browser = remember { Browser(context) }
    DisposableEffect(Unit) { onDispose { browser.stop() } }
    var address by remember { mutableStateOf("") }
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
        Text(s.nearby, fontWeight = FontWeight.Bold)
        if (browser.peers.isEmpty()) Text(s.searching)
        browser.peers.forEach { (name, target) ->
            OutlinedButton({ connect(target.first, target.second) }, Modifier.fillMaxWidth(), enabled = ready) {
                Text(name)
            }
        }
        Text(s.manual)
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), placeholder = { Text("192.168.1.5:40000") }, singleLine = true)
        BigButton(s.connect, enabled = ready && port != null) { connect(manual[0], port!!) }
    }
}

private class AppInfo(val label: String, val file: File, val split: Boolean, val icon: ImageBitmap)

private fun Drawable.render(): ImageBitmap {
    val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, 144, 144)
    draw(Canvas(bitmap))
    return bitmap.asImageBitmap()
}

@Composable
private fun ColumnScope.Apps(s: S, onPick: (List<Item>) -> Unit) {
    val context = LocalContext.current.applicationContext
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    var chosen by remember { mutableStateOf(setOf<AppInfo>()) }
    LaunchedEffect(Unit) {
        thread {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            apps = pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 }
                .map {
                    AppInfo(
                        it.loadLabel(pm).toString(), File(it.sourceDir),
                        !it.splitSourceDirs.isNullOrEmpty(), it.loadIcon(pm).render(),
                    )
                }
                .sortedBy { it.label.lowercase() }
        }
    }
    val list = apps
    if (list == null) {
        Text(s.loading)
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(4),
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
                    .clickable(enabled = !app.split) { chosen = if (app in chosen) chosen - app else chosen + app }
                    .alpha(if (app.split) 0.35f else 1f)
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
                Text(Formatter.formatShortFileSize(context, app.file.length()), fontSize = 10.sp)
            }
        }
    }
    if (list.any { it.split }) Text(s.splitApp, fontSize = 11.sp)
    BigButton(s.done) {
        onPick(chosen.map { app -> Item("${app.label}.apk", app.file.length()) { app.file.inputStream() } })
    }
}

@Composable
private fun Transfer(s: S, session: Session, close: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val receiver = session as? Receiver
    if (receiver != null && session.phase == Phase.WAITING) {
        DisposableEffect(receiver) {
            val advertiser = Advertiser(context, receiver.port)
            onDispose { advertiser.stop() }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (session.phase) {
            Phase.WAITING -> {
                CircularProgressIndicator()
                Text(s.waiting, fontSize = 20.sp)
                val addresses = remember { localAddresses() }
                if (addresses.isEmpty()) Text(s.noNetwork, textAlign = TextAlign.Center)
                else {
                    Text(s.yourAddress)
                    addresses.forEach { Text("\u200E$it:${receiver?.port}", fontSize = 22.sp) }
                }
            }
            Phase.CONNECTING -> { CircularProgressIndicator(); Text(s.connecting) }
            Phase.CONFIRM -> {
                Text("\u200E${session.code}", fontSize = 48.sp, fontWeight = FontWeight.Bold)
                Text(s.codeHint, textAlign = TextAlign.Center)
                session.files.forEach { (name, size) ->
                    Text("$name  •  ${Formatter.formatShortFileSize(context, size)}")
                }
                when {
                    session.answered -> Text(s.waitOther)
                    receiver != null && session.files.isEmpty() -> Text(s.waitSender)
                    else -> {
                        BigButton(if (receiver != null) s.accept else s.matches) { session.answer(true) }
                        TextButton({ session.answer(false) }) { Text(s.reject) }
                    }
                }
            }
            Phase.TRANSFER -> {
                Text(s.transferring, fontSize = 20.sp)
                LinearProgressIndicator(progress = { session.progress }, modifier = Modifier.fillMaxWidth())
                Text("${(session.progress * 100).toInt()}%")
            }
            Phase.DONE -> {
                Text("✓", fontSize = 64.sp, color = MaterialTheme.colorScheme.primary)
                Text(s.success, fontSize = 22.sp)
                if (receiver != null) Text(s.savedTo, textAlign = TextAlign.Center)
                BigButton(s.done, onClick = close)
            }
            Phase.FAILED -> {
                Text(s.failed, fontSize = 20.sp, textAlign = TextAlign.Center)
                BigButton(s.back, onClick = close)
            }
        }
        if (session.phase != Phase.DONE && session.phase != Phase.FAILED) {
            TextButton(close) { Text(s.cancel) }
        }
    }
}

private fun setIcon(context: Context, chosen: String) {
    val pm = context.packageManager
    fun set(name: String, on: Boolean) = pm.setComponentEnabledSetting(
        ComponentName(context.packageName, "com.fluxshare.app.Icon$name"),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )
    set(chosen, true) // enable first so there is always one launcher entry
    ICONS.filter { it.first != chosen }.forEach { set(it.first, false) }
}

@Composable
private fun Settings(
    s: S, theme: Int, lang: String,
    onTheme: (Int) -> Unit, onLang: (String) -> Unit, prefs: SharedPreferences, onReplay: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    var icon by remember { mutableStateOf(prefs.getString("icon", "Blue") ?: "Blue") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.settings, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(s.theme, fontWeight = FontWeight.Bold)
        s.themes.forEachIndexed { i, label -> Choice(label, theme == i) { onTheme(i) } }
        Text(s.language, fontWeight = FontWeight.Bold)
        Choice("العربية", lang == "ar") { onLang("ar") }
        Choice("English", lang == "en") { onLang("en") }
        Text(s.appIcon, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ICONS.forEach { (name, _) ->
                Column(
                    Modifier.clickable {
                        setIcon(context, name)
                        prefs.edit().putString("icon", name).apply()
                        icon = name
                    }.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Logo(60, name)
                    RadioButton(icon == name, null, Modifier.padding(top = 8.dp))
                }
            }
        }
        Text(s.iconNote, fontSize = 12.sp)
        TextButton(onReplay) { Text(s.replay) }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, null)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}
