package com.fluxshare.app

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
