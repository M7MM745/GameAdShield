package com.gameadshield.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import androidx.core.app.NotificationCompat
import com.gameadshield.Engine
import com.gameadshield.R
import com.gameadshield.data.*
import com.gameadshield.dns.Dns
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/**
 * Local-only DNS filter. Only the fake DNS address 10.111.222.2 is routed into the tunnel, so all
 * other traffic never touches the app (low CPU/battery). Blocked names get NXDOMAIN; allowed names
 * are forwarded over a protect()-ed socket straight to the upstream resolver.
 */
class ShieldVpnService : VpnService() {
    companion object {
        val running = MutableStateFlow(false)
        private const val STOP = "com.gameadshield.STOP"
        fun start(c: Context) { c.startService(Intent(c, ShieldVpnService::class.java)) }
        fun stop(c: Context) { c.startService(Intent(c, ShieldVpnService::class.java).setAction(STOP)) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pool = Executors.newFixedThreadPool(6)
    private var tun: ParcelFileDescriptor? = null
    private lateinit var settings: Settings
    @Volatile private var foreground: String? = null
    @Volatile private var filterPkgs: Set<String> = emptySet()
    @Volatile private var gaming = false           // cached: avoids decrypting prefs on every query
    @Volatile private var upstream = "1.1.1.1"
    private var bypass: Set<String>? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { shutdown(); return START_NOT_STICKY }
        if (running.value) return START_STICKY
        settings = Settings(this)
        gaming = settings.gamingMode; upstream = settings.upstreamDns
        running.value = true
        scope.launch {
            AppDb.get(this@ShieldVpnService).profiles().all().collect { list ->
                filterPkgs = list.filter { !it.bypass }.map { it.pkg }.toSet()
                val b = list.filter { it.bypass }.map { it.pkg }.toSet()
                if (b != bypass) { bypass = b; establish(b) }       // re-create tunnel only if bypass set changed
            }
        }
        scope.launch {
            var last = -1L
            while (isActive) {
                gaming = settings.gamingMode; upstream = settings.upstreamDns
                if (gaming) foreground = foregroundApp() ?: foreground
                val n = Stats.blocked.value
                if (n != last) { last = n; notify(n) }
                delay(3000)
            }
        }
        return START_STICKY
    }

    private fun establish(bypassPkgs: Set<String>) {
        val b = Builder().setSession("Game Ad Shield").addAddress("10.111.222.1", 32)
            .addDnsServer("10.111.222.2").addRoute("10.111.222.2", 32).setMtu(1500).setBlocking(true)
        bypassPkgs.forEach { try { b.addDisallowedApplication(it) } catch (_: Exception) {} }
        val fd = b.establish() ?: run { shutdown(); return }
        val old = tun; tun = fd
        old?.close()
        Thread { loop(fd) }.apply { isDaemon = true }.start()
    }

    /** In Gaming Mode only selected games are filtered; otherwise everything not bypassed is. */
    private fun filteringActive(pkg: String?) = !gaming || ((pkg ?: foreground) in filterPkgs)

    private fun loop(fd: ParcelFileDescriptor) {
        val ins = FileInputStream(fd.fileDescriptor)
        val outs = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        while (true) {
            val n = try { ins.read(buf) } catch (_: Exception) { break }
            if (n < 0) break
            if (n == 0) continue
            handle(buf.copyOf(n), outs)
        }
    }

    /** Best effort (Android 10+): which app sent this DNS query? Null when unknown. */
    private fun ownerPkg(p: ByteArray, ihl: Int): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        return try {
            val cm = getSystemService(ConnectivityManager::class.java)
            val sp = ((p[ihl].toInt() and 255) shl 8) or (p[ihl + 1].toInt() and 255)
            val src = InetSocketAddress(InetAddress.getByAddress(p.copyOfRange(12, 16)), sp)
            val dst = InetSocketAddress(InetAddress.getByAddress(p.copyOfRange(16, 20)), 53)
            val uid = cm.getConnectionOwnerUid(OsConstants.IPPROTO_UDP, src, dst)
            if (uid < 0) null else packageManager.getPackagesForUid(uid)?.firstOrNull()?.takeIf { it != "android" }
        } catch (_: Exception) { null }
    }

    private fun handle(p: ByteArray, outs: FileOutputStream) {
        if ((p[0].toInt() shr 4) != 4) return
        val ihl = (p[0].toInt() and 0x0f) * 4
        if (p[9].toInt() != 17 || p.size < ihl + 8 + 12) return
        if ((((p[ihl + 2].toInt() and 255) shl 8) or (p[ihl + 3].toInt() and 255)) != 53) return
        val dns = p.copyOfRange(ihl + 8, p.size)
        val name = Dns.qname(dns) ?: return
        val pkg = if (gaming || Engine.core.hasAppRules) ownerPkg(p, ihl) else null
        val block = filteringActive(pkg) && Engine.core.isBlocked(name, pkg)
        Stats.record(name, block)
        if (block) { write(outs, Dns.wrap(p, ihl, Dns.nxdomain(dns))); return }
        pool.execute {
            try {
                DatagramSocket().use { s ->
                    protect(s)                                  // keep upstream traffic outside the tunnel
                    s.soTimeout = 4000
                    val up = InetAddress.getByName(upstream)    // IP literal: no lookup
                    s.send(DatagramPacket(dns, dns.size, up, 53))
                    val r = ByteArray(4096)
                    val pk = DatagramPacket(r, r.size)
                    s.receive(pk)
                    write(outs, Dns.wrap(p, ihl, r.copyOf(pk.length)))
                }
            } catch (_: Exception) {}
        }
    }

    private fun write(o: FileOutputStream, b: ByteArray) { try { synchronized(o) { o.write(b) } } catch (_: Exception) {} }

    @Suppress("DEPRECATION")
    private fun foregroundApp(): String? {
        val m = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val ev = m.queryEvents(now - 15000, now); val e = UsageEvents.Event(); var last: String? = null
        while (ev.hasNextEvent()) { ev.getNextEvent(e); if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) last = e.packageName }
        return last
    }

    private fun notify(blocked: Long) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("status", "Protection status", NotificationManager.IMPORTANCE_LOW))
        nm.notify(1, NotificationCompat.Builder(this, "status").setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(getString(R.string.on_status)).setContentText(getString(R.string.notif_text, blocked))
            .setOngoing(true).setOnlyAlertOnce(true).build())
    }

    private fun shutdown() {
        if (::settings.isInitialized) { settings.totalBlocked = Stats.blocked.value; settings.totalQueries = Stats.total.value }
        scope.coroutineContext.cancelChildren()
        tun?.close(); tun = null; bypass = null
        getSystemService(NotificationManager::class.java).cancel(1)
        running.value = false
        stopSelf()
    }

    override fun onRevoke() { shutdown() }
    override fun onDestroy() { running.value = false; scope.cancel(); pool.shutdownNow(); tun?.close(); super.onDestroy() }
}
