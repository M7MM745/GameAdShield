package com.gameadshield.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import com.gameadshield.R
import com.gameadshield.vpn.ShieldVpnService

class MainActivity : AppCompatActivity() {
    private val vm by viewModels<MainVM>()
    private var explain by mutableStateOf(false)
    private val vpnPerm = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) ShieldVpnService.start(this)
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { startProtection() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ShieldTheme {
                AppRoot(vm,
                    onToggle = { if (ShieldVpnService.running.value) ShieldVpnService.stop(this) else explain = true },
                    onUsage = { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                    onLanguage = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it)) })
                if (explain) AlertDialog(
                    onDismissRequest = { explain = false },
                    title = { Text(stringResource(R.string.vpn_title)) },
                    text = { Text(stringResource(R.string.vpn_body)) },
                    confirmButton = { TextButton(onClick = { explain = false; begin() }) { Text(stringResource(R.string.continue_)) } },
                    dismissButton = { TextButton(onClick = { explain = false }) { Text(stringResource(R.string.cancel)) } })
            }
        }
    }

    private fun begin() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) else startProtection()
    }
    private fun startProtection() {
        val i = VpnService.prepare(this)
        if (i != null) vpnPerm.launch(i) else ShieldVpnService.start(this)
    }
}
