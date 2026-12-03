package com.gameadshield.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gameadshield.App
import com.gameadshield.data.*
import com.gameadshield.vpn.ShieldVpnService
import com.gameadshield.work.FilterUpdateWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AppInfo(val pkg: String, val label: String)

class MainVM(private val app: Application) : AndroidViewModel(app) {
    private val db = AppDb.get(app)
    val settings = Settings(app)
    val running = ShieldVpnService.running
    val rules = db.rules().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val profiles = db.profiles().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val gaming = MutableStateFlow(settings.gamingMode)
    val dns = MutableStateFlow(settings.upstreamDns)
    val autoUpdate = MutableStateFlow(settings.autoUpdate)
    val updating = MutableStateFlow(false)
    val apps = MutableStateFlow<List<AppInfo>>(emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = app.packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            apps.value = pm.queryIntentActivities(i, 0).map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .filter { it.pkg != app.packageName }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
        }
    }

    fun setGaming(v: Boolean) { settings.gamingMode = v; gaming.value = v }
    fun setAuto(v: Boolean) { settings.autoUpdate = v; autoUpdate.value = v; (app as App).schedule(v) }
    fun saveDns(v: String): Boolean {
        if (!Regex("^(\\d{1,3}\\.){3}\\d{1,3}$").matches(v.trim()) || v.trim().split('.').any { it.toInt() > 255 }) return false
        settings.upstreamDns = v.trim(); dns.value = v.trim(); return true
    }
    private fun clean(d: String) = d.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/')
    fun addRule(d: String, allow: Boolean) { val x = clean(d); if (x.contains('.')) viewModelScope.launch(Dispatchers.IO) { db.rules().put(Rule(x, allow)) } }
    fun delRule(r: Rule) { viewModelScope.launch(Dispatchers.IO) { db.rules().del(r) } }
    fun setProfile(a: AppInfo, bypass: Boolean) { viewModelScope.launch(Dispatchers.IO) { db.profiles().put(GameProfile(a.pkg, a.label, bypass)) } }
    fun clearProfile(pkg: String) { viewModelScope.launch(Dispatchers.IO) { db.profiles().del(pkg) } }
    fun addList(u: String) { if (u.trim().startsWith("https://")) { settings.lists = settings.lists + u.trim(); updateNow() } }
    fun updateNow() { viewModelScope.launch { updating.value = true; FilterUpdateWorker.updateAll(app); updating.value = false } }
}
