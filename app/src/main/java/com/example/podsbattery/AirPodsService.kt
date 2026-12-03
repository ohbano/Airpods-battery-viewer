package com.example.podsbattery

import android.app.*
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

class AirPodsService : Service() {
    private lateinit var nm: NotificationManager
    private lateinit var wm: WindowManager
    private var overlay: View? = null
    private var overlayText: TextView? = null
    private var scanner: BluetoothLeScanner? = null
    private var text = "Waiting for AirPods…"

    private val acl = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val dev: BluetoothDevice? =
                if (Build.VERSION.SDK_INT >= 33)
                    i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            val name = try { dev?.name } catch (e: SecurityException) { null }
            // Change this filter if you renamed your AirPods to something without "AirPods"
            if (name?.contains("pods", ignoreCase = true) != true) return
            if (i.action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                text = "Connected – reading battery…"
                showOverlay()
                startScan()
            } else {
                text = "AirPods disconnected (last known below)\n" + text.substringAfter('\n', "")
            }
            render()
        }
    }

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) {
            if (r.rssi < -65) return // only the pair closest to the phone
            val data = r.scanRecord?.getManufacturerSpecificData(0x004C) ?: return
            val s = PodsParser.parse(data) ?: return
            val t = s.describe()
            if (t != text) { text = t; render() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        nm.createNotificationChannel(
            NotificationChannel("pods", "AirPods battery", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(1, buildNotification())
        val f = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        registerReceiver(acl, f)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra("show", false) == true) showOverlay()
        startScan()
        return START_STICKY
    }

    private fun startScan() {
        try {
            val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
            if (adapter == null || !adapter.isEnabled) return
            scanner?.stopScan(scanCb)
            scanner = adapter.bluetoothLeScanner
            val filter = ScanFilter.Builder()
                .setManufacturerData(0x004C, byteArrayOf(0x07, 0x19), byteArrayOf(-1, -1)).build()
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
            scanner?.startScan(listOf(filter), settings, scanCb)
        } catch (e: SecurityException) { /* permission not granted yet */ }
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "pods")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("AirPods battery")
            .setContentText(text.replace('\n', ' '))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    private fun render() {
        nm.notify(1, buildNotification())
        overlayText?.text = text
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun showOverlay() {
        if (overlay != null || !Settings.canDrawOverlays(this)) return
        val tv = TextView(this).apply {
            this.text = this@AirPodsService.text
            setTextColor(Color.WHITE); textSize = 16f
        }
        val close = Button(this).apply {
            this.text = "✕"; setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { hideOverlay() } // only the user closing it removes the popup
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(12), dp(8), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2222222")); cornerRadius = dp(24).toFloat()
            }
            addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
            addView(close, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(72); x = 0
            horizontalMargin = 0.04f
        }
        wm.addView(row, lp)
        overlay = row; overlayText = tv
    }

    private fun hideOverlay() {
        overlay?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        overlay = null; overlayText = null
    }

    override fun onDestroy() {
        try { scanner?.stopScan(scanCb) } catch (_: Exception) {}
        try { unregisterReceiver(acl) } catch (_: Exception) {}
        hideOverlay()
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try { c.startForegroundService(Intent(c, AirPodsService::class.java)) } catch (_: Exception) {}
    }
}
