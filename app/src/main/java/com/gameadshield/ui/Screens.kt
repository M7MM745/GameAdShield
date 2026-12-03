package com.gameadshield.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameadshield.R
import com.gameadshield.data.Stats

val Bg = Color(0xFF0A0A14); val CardBg = Color(0xFF15152B); val Blue = Color(0xFF00C8FF); val Purple = Color(0xFFB026FF)

@Composable fun ShieldTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = Blue, secondary = Purple, background = Bg, surface = CardBg,
        onBackground = Color.White, onSurface = Color.White), content = content)

@Composable fun AppRoot(vm: MainVM, onToggle: () -> Unit, onUsage: () -> Unit, onLanguage: (String) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf(Icons.Default.Home to R.string.tab_home, Icons.Default.PlayArrow to R.string.tab_games,
        Icons.Default.Lock to R.string.tab_rules, Icons.Default.Settings to R.string.tab_settings)
    Scaffold(containerColor = Bg, bottomBar = {
        NavigationBar(containerColor = CardBg) {
            tabs.forEachIndexed { i, (ic, l) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, null) }, label = { Text(stringResource(l)) })
            }
        }
    }) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) { 0 -> Dashboard(vm, onToggle); 1 -> Games(vm, onUsage); 2 -> Rules(vm); else -> SettingsScreen(vm, onLanguage) }
        }
    }
}

@Composable private fun Stat(v: String, label: Int, m: Modifier) = Card(m, colors = CardDefaults.cardColors(containerColor = CardBg)) {
    Column(Modifier.padding(12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Blue)
        Text(stringResource(label), fontSize = 12.sp)
    }
}

@Composable fun Dashboard(vm: MainVM, onToggle: () -> Unit) {
    val on by vm.running.collectAsState()
    val blocked by Stats.blocked.collectAsState(); val total by Stats.total.collectAsState(); val recent by Stats.recent.collectAsState()
    val pulse by rememberInfiniteTransition(label = "p").animateFloat(1f, if (on) 1.07f else 1f,
        infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "s")
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Box(Modifier.size(190.dp).scale(pulse).clip(CircleShape)
                .background(Brush.linearGradient(if (on) listOf(Blue, Purple) else listOf(Color(0xFF2A2A44), Color(0xFF1A1A30))))
                .clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                Text(if (on) "ON" else "OFF", fontSize = 40.sp, fontWeight = FontWeight.Bold)
            }
        }
        item { Text(stringResource(if (on) R.string.on_status else R.string.off_status)) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("$blocked", R.string.blocked, Modifier.weight(1f))
                Stat("$total", R.string.queries, Modifier.weight(1f))
                Stat(if (total > 0) "${blocked * 100 / total}%" else "0%", R.string.percent, Modifier.weight(1f))
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.limits_title), fontWeight = FontWeight.Bold, color = Purple)
                    Text(stringResource(R.string.limits_body), fontSize = 13.sp)
                }
            }
        }
        item { Text(stringResource(R.string.recent), fontWeight = FontWeight.Bold) }
        items(recent.take(15)) { e ->
            Text(e.domain, color = if (e.blocked) Purple else Blue, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable fun Games(vm: MainVM, onUsage: () -> Unit) {
    val gaming by vm.gaming.collectAsState(); val apps by vm.apps.collectAsState(); val profiles by vm.profiles.collectAsState()
    val map = profiles.associateBy { it.pkg }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gaming_mode), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Switch(gaming, { vm.setGaming(it) })
            }
            Text(stringResource(R.string.gaming_desc), fontSize = 13.sp)
            OutlinedButton(onUsage) { Text(stringResource(R.string.usage_access)) }
        }
        items(apps, key = { it.pkg }) { a ->
            val p = map[a.pkg]
            Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
                Column(Modifier.padding(10.dp)) {
                    Text(a.label, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(p == null, { vm.clearProfile(a.pkg) }, { Text(stringResource(R.string.none)) })
                        FilterChip(p != null && !p.bypass, { vm.setProfile(a, false) }, { Text(stringResource(R.string.filter)) })
                        FilterChip(p?.bypass == true, { vm.setProfile(a, true) }, { Text(stringResource(R.string.bypass)) })
                    }
                }
            }
        }
    }
}

@Composable fun Rules(vm: MainVM) {
    val rules by vm.rules.collectAsState(); val updating by vm.updating.collectAsState()
    var d by remember { mutableStateOf("") }; var url by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            OutlinedTextField(d, { d = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.domain)) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ vm.addRule(d, false); d = "" }) { Text(stringResource(R.string.block)) }
                Button({ vm.addRule(d, true); d = "" }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text(stringResource(R.string.allow)) }
            }
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.list_url)) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ vm.addList(url); url = "" }) { Text(stringResource(R.string.add_list)) }
                OutlinedButton({ vm.updateNow() }, enabled = !updating) { Text(stringResource(if (updating) R.string.updating else R.string.update_now)) }
            }
        }
        items(rules, key = { it.domain }) { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text((if (r.allow) "✔ " else "✖ ") + r.domain, Modifier.weight(1f), color = if (r.allow) Blue else Purple)
                IconButton({ vm.delRule(r) }) { Icon(Icons.Default.Delete, null) }
            }
        }
    }
}

@Composable fun SettingsScreen(vm: MainVM, onLanguage: (String) -> Unit) {
    val dns by vm.dns.collectAsState(); val auto by vm.autoUpdate.collectAsState()
    var field by remember(dns) { mutableStateOf(dns) }; var bad by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            OutlinedTextField(field, { field = it; bad = false }, Modifier.fillMaxWidth(), isError = bad, singleLine = true,
                label = { Text(stringResource(R.string.dns_server)) })
            Button({ bad = !vm.saveDns(field) }) { Text(stringResource(R.string.save)) }
        }
        item { Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.auto_update), Modifier.weight(1f)); Switch(auto, { vm.setAuto(it) }) } }
        item {
            Text(stringResource(R.string.language), fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ onLanguage("en") }) { Text("English") }
                OutlinedButton({ onLanguage("ar") }) { Text("العربية") }
            }
        }
        item { Text(stringResource(R.string.privacy_title), fontWeight = FontWeight.Bold, color = Blue); Text(stringResource(R.string.privacy_body), fontSize = 13.sp) }
        item { Text(stringResource(R.string.vpn_title), fontWeight = FontWeight.Bold, color = Blue); Text(stringResource(R.string.vpn_body), fontSize = 13.sp) }
    }
}
