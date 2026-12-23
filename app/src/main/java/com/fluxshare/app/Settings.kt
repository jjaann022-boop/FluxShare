package com.fluxshare.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun Section(icon: Int, color: Long, title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).background(Color(color), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Color.White) }
                Spacer(Modifier.width(12.dp))
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun Chips(labels: List<String>, selected: Int, perRow: Int, pick: (Int) -> Unit) {
    labels.withIndex().chunked(perRow).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (i, label) ->
                FilterChip(selected == i, { pick(i) }, { Text(label, maxLines = 1) }, Modifier.weight(1f))
            }
            repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(on, change)
    }
}

@Composable
fun SettingsPage(s: S) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF4AA8FF), Color(0xFF1A52E0))), RoundedCornerShape(24.dp))
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo(56)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("FluxShare", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${s.version} $version", color = Color.White, fontSize = 13.sp)
            }
        }
        Section(R.drawable.i_globe, 0xFF3B82F6, s.language) {
            Chips(LANGUAGES.map { it.second }, LANGUAGES.indexOfFirst { it.first == Config.lang }, 2) { i ->
                Config.edit { lang = LANGUAGES[i].first }
            }
        }
        Section(R.drawable.i_theme, 0xFF6366F1, s.theme) {
            Chips(listOf(s.system, s.light, s.dark, s.black), Config.theme, 2) { i -> Config.edit { theme = i } }
        }
        Section(R.drawable.i_drop, 0xFFEC4899, s.accent) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ACCENTS.forEachIndexed { i, color ->
                    Box(
                        Modifier.size(44.dp).background(color.second, CircleShape)
                            .clickable { Config.edit { accent = i } },
                        contentAlignment = Alignment.Center,
                    ) { if (Config.accent == i) Text("✓", color = Color.White, fontSize = 20.sp) }
                }
            }
        }
        Section(R.drawable.i_phone, 0xFF10B981, s.deviceName) {
            OutlinedTextField(
                Config.deviceName, { value -> Config.edit { deviceName = value.take(20) } },
                Modifier.fillMaxWidth(), singleLine = true,
            )
        }
        Section(R.drawable.i_grid, 0xFFF59E0B, s.columns) {
            Chips(listOf("3", "4", "5"), Config.columns - 3, 3) { i -> Config.edit { columns = i + 3 } }
            Toggle(s.systemApps, Config.systemApps) { v -> Config.edit { systemApps = v } }
        }
        Section(R.drawable.i_settings, 0xFF64748B, s.settings) {
            Toggle(s.showIntro, Config.intro) { v -> Config.edit { intro = v } }
            Toggle(s.vibration, Config.haptics) { v -> Config.edit { haptics = v } }
            Toggle(s.keepOn, Config.keepOn) { v -> Config.edit { keepOn = v } }
        }
        BigButton(s.invite) { invite(context, s) }
    }
}
