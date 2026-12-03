package com.example.podsbattery

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView

class MainActivity : Activity() {
    private var asked = false
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        status = TextView(this).apply {
            textSize = 18f
            setPadding(48, 120, 48, 48)
            text = "Pods Battery\n\nGrant the permissions it asks for, then connect your AirPods."
        }
        setContentView(status)
    }

    override fun onResume() {
        super.onResume()
        val need = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            need += Manifest.permission.BLUETOOTH_SCAN
            need += Manifest.permission.BLUETOOTH_CONNECT
        } else need += Manifest.permission.ACCESS_FINE_LOCATION
        if (Build.VERSION.SDK_INT >= 33) need += Manifest.permission.POST_NOTIFICATIONS
        val missing = need.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            if (!asked) { asked = true; requestPermissions(missing.toTypedArray(), 1) }
            status.text = "Permissions needed – please allow them."
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            status.text = "Allow “Display over other apps” for Pods Battery, then come back."
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
            return
        }
        startForegroundService(Intent(this, AirPodsService::class.java).putExtra("show", true))
        status.text = "Running ✅\n\nConnect your AirPods and the popup and notification will appear."
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        asked = false
        onResume()
    }
}
