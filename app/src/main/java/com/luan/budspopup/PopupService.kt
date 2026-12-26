package com.luan.budspopup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

/**
 * Serviço em primeiro plano que escuta a conexão dos fones e mostra um card
 * por cima de qualquer app, parecido com o pop-up do AirPods no iPhone.
 *
 * Ao abrir o case, os Galaxy Buds reconectam ao celular. É esse evento de
 * conexão que dispara o card (cerca de 1 a 2 segundos depois da tampa abrir).
 */
class PopupService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var card: LinearLayout? = null
    private var batteryView: TextView? = null
    private var currentAddress: String? = null
    private val dismissRunnable = Runnable { dismissCard() }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = deviceFrom(intent)
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    if (device != null && looksLikeBuds(device)) {
                        currentAddress = device.address
                        showCard(nameOf(device))
                        scheduleBatteryReads(device)
                    }
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (device != null && device.address == currentAddress) {
                        handler.postDelayed({ dismissCard() }, 800)
                    }
                }
                ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                    if (device != null && device.address == currentAddress) updateBattery(level)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Buds Popup ativo")
            .setContentText("Esperando você abrir o case dos fones")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(1, notification)
        }

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra("test", false) == true) {
            showCard("Galaxy Buds Core (teste)")
            updateBattery(80, example = true)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        try {
            unregisterReceiver(receiver)
        } catch (_: Exception) {
        }
        handler.removeCallbacksAndMessages(null)
        card?.let { runCatching { windowManager?.removeView(it) } }
        card = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------- Bluetooth

    @Suppress("DEPRECATION")
    private fun deviceFrom(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private fun nameOf(device: BluetoothDevice): String = try {
        device.name ?: "Fones Bluetooth"
    } catch (_: SecurityException) {
        "Fones Bluetooth"
    }

    private fun looksLikeBuds(device: BluetoothDevice): Boolean =
        nameOf(device).contains("buds", ignoreCase = true)

    /** getBatteryLevel() é uma API escondida do Android; pode não existir ou devolver -1. */
    private fun readBattery(device: BluetoothDevice): Int = try {
        BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as Int
    } catch (_: Throwable) {
        -1
    }

    private fun scheduleBatteryReads(device: BluetoothDevice) {
        for (delay in longArrayOf(500, 2000, 4500)) {
            handler.postDelayed({ updateBattery(readBattery(device)) }, delay)
        }
    }

    // --------------------------------------------------------------------- Card

    private fun updateBattery(level: Int, example: Boolean = false) {
        val view = batteryView ?: return
        view.text = when {
            level in 0..100 && example -> "Bateria: $level% (exemplo)"
            level in 0..100 -> "Bateria: $level%"
            else -> "Bateria: o Android não informou"
        }
    }

    private fun showCard(name: String) {
        if (!Settings.canDrawOverlays(this)) return
        dismissCard()

        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val dp = resources.displayMetrics.density
        val radius = 28 * dp

        val background = GradientDrawable().apply {
            setColor(Color.parseColor("#F01C1C1E"))
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            this.background = background
            setPadding((24 * dp).toInt(), (20 * dp).toInt(), (24 * dp).toInt(), (36 * dp).toInt())
            alpha = 0f
        }

        root.addView(label("🎧", 52f, Color.WHITE, bold = false))
        root.addView(label(name, 19f, Color.WHITE, bold = true))
        root.addView(label("Conectado", 14f, Color.parseColor("#9A9AA0"), bold = false))
        val battery = label("Bateria: lendo…", 17f, Color.WHITE, bold = false).apply {
            setPadding(0, (14 * dp).toInt(), 0, 0)
        }
        root.addView(battery)

        var startY = 0f
        root.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    handler.removeCallbacks(dismissRunnable)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - startY
                    if (dy > 0) v.translationY = dy
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dy = event.rawY - startY
                    if (abs(dy) < 10 * dp || v.translationY > v.height * 0.3f) {
                        dismissCard()
                    } else {
                        v.animate().translationY(0f).setDuration(150).start()
                        handler.postDelayed(dismissRunnable, 4000)
                    }
                }
            }
            true
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM }

        try {
            wm.addView(root, params)
        } catch (_: Exception) {
            return
        }
        card = root
        batteryView = battery

        root.post {
            root.translationY = root.height.toFloat()
            root.alpha = 1f
            root.animate().translationY(0f).setDuration(280).start()
        }
        handler.postDelayed(dismissRunnable, 7000)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun dismissCard() {
        handler.removeCallbacks(dismissRunnable)
        val view = card ?: return
        card = null
        batteryView = null
        view.animate()
            .translationY(view.height.toFloat())
            .setDuration(200)
            .withEndAction { runCatching { windowManager?.removeView(view) } }
            .start()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Buds Popup", NotificationManager.IMPORTANCE_MIN)
        )
    }

    companion object {
        private const val CHANNEL_ID = "buds_popup"
        private const val ACTION_BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}
