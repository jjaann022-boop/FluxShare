package com.fluxshare.app

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

fun achievementName(s: S, id: String): String = when (id) {
    "first_xo" -> s.aXo
    "snake" -> s.aSnake
    "memory" -> s.aMemory
    "reaction" -> s.aReaction
    "big" -> s.aBig
    "wins" -> s.aWins
    "explorer" -> s.aExplorer
    "sent" -> s.aSent
    else -> s.aReceived
}

private fun fileType(name: String): String = name.substringAfterLast('.', "").uppercase().take(6).ifEmpty { "—" }

@Composable
fun HistoryList(s: S, open: (Entry) -> Unit) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(0) }
    val list = History.entries.filter { filter == 0 || (filter == 1) == it.sent }
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(s.all, s.sentFilter, s.receivedFilter).forEachIndexed { i, label ->
                FilterChip(filter == i, { filter = i }, { Text(label) })
            }
            Spacer(Modifier.weight(1f))
            if (History.entries.isNotEmpty()) TextButton({ History.clear() }) { Text(s.clear) }
        }
        if (list.isEmpty()) Text(s.noHistory, Modifier.padding(24.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list) { e ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (e.sent) "↑" else "↓", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val status = when (e.outcome) {
                                Outcome.DONE -> "✓ " + s.success
                                Outcome.FAILED -> "✗ " + s.failed
                                Outcome.CANCELLED -> "— " + s.cancelled
                            }
                            val date = DateUtils.getRelativeTimeSpanString(e.time).toString()
                            Text("${fileType(e.name)} • ${Formatter.formatShortFileSize(context, e.size)} • $date", fontSize = 12.sp)
                            Text(status, fontSize = 12.sp)
                        }
                        if (e.uri != null && e.outcome == Outcome.DONE) TextButton({ open(e) }) { Text(s.openFile) }
                    }
                }
            }
        }
    }
}

@Composable
fun TrophyPage(s: S) {
    var tab by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(s.achievements, s.leaderboard).forEachIndexed { i, label ->
                FilterChip(tab == i, { tab = i }, { Text(label) }, Modifier.weight(1f))
            }
        }
        if (tab == 0) {
            Records.achievements.forEach { a ->
                val progress = a.progress().coerceAtMost(a.goal)
                val done = progress >= a.goal
                Card(Modifier.fillMaxWidth().alpha(if (done) 1f else 0.6f)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (done) a.icon else "🔒", fontSize = 28.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(achievementName(s, a.id), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { progress.toFloat() / a.goal }, modifier = Modifier.fillMaxWidth())
                            Text("$progress / ${a.goal}", fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            val names = gameNames(s)
            val shown = names.indices.filter { Records.scores(it).isNotEmpty() || Records.wins(it) > 0 }
            if (shown.isEmpty()) Text(s.noScores, Modifier.padding(16.dp))
            shown.forEach { game ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(names[game], fontWeight = FontWeight.Bold)
                        if (Records.wins(game) > 0) Text("${s.winsLabel}: ${Records.wins(game)}")
                        Records.scores(game).forEachIndexed { i, score ->
                            Row {
                                Text("${i + 1}. ${score.name}", Modifier.weight(1f))
                                Text(if (game == 11) "${score.value} ms" else "${score.value}")
                            }
                        }
                    }
                }
            }
        }
        TextButton({ confirm = true }) { Text(s.reset) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        text = { Text(s.resetAsk) },
        confirmButton = { TextButton({ Records.reset(); confirm = false }) { Text(s.reset) } },
        dismissButton = { TextButton({ confirm = false }) { Text(s.cancel) } },
    )
}

/** Small banner that slides in when an achievement is unlocked. */
@Composable
fun UnlockBanner(s: S, modifier: Modifier) {
    val id = Records.unlocked
    var last by remember { mutableStateOf("") }
    if (id != null) last = id
    LaunchedEffect(id) {
        if (id != null) {
            delay(2500)
            Records.unlocked = null
        }
    }
    AnimatedVisibility(
        id != null, modifier,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        Card(shape = RoundedCornerShape(20.dp), elevation = CardDefaults.cardElevation(8.dp)) {
            Text("🏆  ${achievementName(s, last)}", Modifier.padding(16.dp), fontWeight = FontWeight.Bold)
        }
    }
}
