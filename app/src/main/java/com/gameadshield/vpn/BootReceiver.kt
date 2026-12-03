package com.gameadshield.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.gameadshield.data.Settings

/** Restarts protection after boot, only if the user enabled it and VPN permission was already granted. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED && Settings(c).startOnBoot && VpnService.prepare(c) == null)
            ShieldVpnService.start(c)
    }
}
