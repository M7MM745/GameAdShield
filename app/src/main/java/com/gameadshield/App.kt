package com.gameadshield

import android.app.Application
import androidx.work.*
import com.gameadshield.data.*
import com.gameadshield.dns.AppSets
import com.gameadshield.dns.BlocklistEngine
import com.gameadshield.work.FilterUpdateWorker
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.TimeUnit

object Engine {
    val core = BlocklistEngine()
    fun reload(ctx: android.content.Context) {
        val s = HashSet<String>()
        fun add(l: String) { BlocklistEngine.parse(l)?.let { s.add(it) } }
        try { ctx.assets.open("blocklist.txt").bufferedReader().useLines { it.forEach(::add) } } catch (_: Exception) {}
        File(ctx.filesDir, "filters").listFiles { f -> f.name.endsWith(".txt") }?.forEach { f ->
            try { f.useLines { it.forEach(::add) } } catch (_: Exception) {}
        }
        core.setLists(s)
    }
}

class App : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun onCreate() {
        super.onCreate()
        val s = Settings(this)
        Stats.blocked.value = s.totalBlocked; Stats.total.value = s.totalQueries
        scope.launch { Engine.reload(this@App) }
        scope.launch {
            AppDb.get(this@App).rules().all().collect { r ->
                Engine.core.setCustom(r.filter { !it.allow }.map { it.domain }.toSet(), r.filter { it.allow }.map { it.domain }.toSet())
            }
        }
        scope.launch {
            AppDb.get(this@App).appRules().all().collect { all ->
                Engine.core.setAppRules(all.groupBy { it.pkg }.mapValues { (_, l) ->
                    AppSets(l.filter { !it.allow }.map { it.domain }.toSet(), l.filter { it.allow }.map { it.domain }.toSet())
                })
            }
        }
        schedule(s.autoUpdate)
    }
    fun schedule(on: Boolean) {
        val wm = WorkManager.getInstance(this)
        if (!on) { wm.cancelUniqueWork("filters"); return }
        val req = PeriodicWorkRequestBuilder<FilterUpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()).build()
        wm.enqueueUniquePeriodicWork("filters", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
