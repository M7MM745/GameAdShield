package com.gameadshield.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.gameadshield.ui.MainActivity

/** Quick Settings tile: one-tap on/off from the notification shade. */
class ShieldTile : TileService() {
    override fun onStartListening() { paint(ShieldVpnService.running.value) }

    @Suppress("DEPRECATION")
    override fun onClick() {
        if (ShieldVpnService.running.value) { ShieldVpnService.stop(this); paint(false) }
        else if (VpnService.prepare(this) == null) { ShieldVpnService.start(this); paint(true) }
        else {   // permission not granted yet: open the app to ask
            val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34)
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
            else startActivityAndCollapse(i)
        }
    }

    private fun paint(on: Boolean) {
        qsTile?.apply { state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; updateTile() }
    }
}
