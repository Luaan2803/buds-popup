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
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

object BudsPopupState {
    @Volatile var running: Boolean = false
}

class PopupService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var card: FrameLayout? = null
    private var phoneBatteryView: TextView? = null
    private var caseBatteryView: TextView? = null
    private var currentAddress: String? = null
    private var previewShowing = false
    private val dismissRunnable = Runnable { dismissCard() }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = deviceFrom(intent)
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    if (device != null && looksLikeBuds(device)) {
                        currentAddress = device.address
                        previewShowing = false
                        showCard(preview = false)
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
                    if (device != null && device.address == currentAddress && !previewShowing) updateBattery(level)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        BudsPopupState.running = true
        createChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Buds Popup ativo")
            .setContentText("Esperando os fones conectarem")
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
        if (intent?.getBooleanExtra(EXTRA_PREVIEW, false) == true) {
            previewShowing = true
            showCard(preview = true)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        BudsPopupState.running = false
        runCatching { unregisterReceiver(receiver) }
        handler.removeCallbacksAndMessages(null)
        card?.let { runCatching { windowManager?.removeView(it) } }
        card = null
        phoneBatteryView = null
        caseBatteryView = null
        super.onDestroy()
    }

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

    private fun readBattery(device: BluetoothDevice): Int = try {
        BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as Int
    } catch (_: Throwable) {
        -1
    }

    private fun scheduleBatteryReads(device: BluetoothDevice) {
        for (delay in longArrayOf(500, 2000, 4500)) {
            handler.postDelayed({
                if (device.address == currentAddress && !previewShowing) updateBattery(readBattery(device))
            }, delay)
        }
    }

    private fun showCard(preview: Boolean) {
        if (!Settings.canDrawOverlays(this)) return
        dismissCard(immediate = true)

        val density = resources.displayMetrics.density
        val screenWidth = resources.displayMetrics.widthPixels
        val width = screenWidth - dp(24)
        val height = width / 3
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Galaxy Buds Core de Luan"
        }
        val artwork = ImageView(this).apply {
            setImageResource(R.drawable.buds_popup_capsule)
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = ""
        }
        root.addView(artwork, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        phoneBatteryView = percentageLabel("—")
        caseBatteryView = percentageLabel("—")
        root.addView(phoneBatteryView, valueLayout(width, height, .515f, .575f))
        root.addView(caseBatteryView, valueLayout(width, height, .815f, .575f))

        var startY = 0f
        root.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    handler.removeCallbacks(dismissRunnable)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - startY
                    if (dy > 0) view.translationY = dy
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dy = event.rawY - startY
                    if (abs(dy) < 10 * density || view.translationY > view.height * .3f) {
                        dismissCard()
                    } else {
                        view.animate().translationY(0f).setDuration(170).start()
                        handler.postDelayed(dismissRunnable, if (preview) 6000 else 8000)
                    }
                }
            }
            true
        }

        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(62)
        }

        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        try {
            wm.addView(root, params)
        } catch (_: Exception) {
            return
        }
        card = root

        root.scaleX = 18f / params.width
        root.scaleY = 18f / params.height
        root.alpha = .2f
        root.translationY = -dp(28).toFloat()
        root.animate()
            .scaleX(1.035f)
            .scaleY(1.035f)
            .translationY(0f)
            .alpha(1f)
            .setDuration(430)
            .setInterpolator(OvershootInterpolator(.52f))
            .withEndAction { root.animate().scaleX(1f).scaleY(1f).setDuration(120).start() }
            .start()
        phoneBatteryView?.apply {
            alpha = 0f
            animate().alpha(1f).setStartDelay(110).setDuration(230).start()
        }
        caseBatteryView?.apply {
            alpha = 0f
            animate().alpha(1f).setStartDelay(110).setDuration(230).start()
        }
        handler.postDelayed(dismissRunnable, if (preview) 6000 else 8000)
    }

    private fun percentageLabel(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        setTextColor(Color.rgb(211, 212, 215))
        includeFontPadding = false
    }

    private fun dismissCard(immediate: Boolean = false) {
        handler.removeCallbacks(dismissRunnable)
        val oldCard = card ?: return
        card = null
        phoneBatteryView = null
        caseBatteryView = null
        val remove: () -> Unit = {
            runCatching { windowManager?.removeView(oldCard) }
            Unit
        }
        if (immediate) {
            remove()
        } else {
            oldCard.animate()
                .alpha(0f)
                .translationY(-dp(22).toFloat())
                .setDuration(160)
                .withEndAction(remove)
                .start()
        }
    }

    private fun valueLayout(width: Int, height: Int, centerX: Float, centerY: Float) =
        FrameLayout.LayoutParams(dp(58), dp(30)).apply {
            leftMargin = (width * centerX - dp(29)).toInt()
            topMargin = (height * centerY - dp(15)).toInt()
        }

    private fun updateBattery(level: Int) {
        phoneBatteryView?.text = level.takeIf { it in 0..100 }?.let { "$it%" } ?: "—"
        caseBatteryView?.text = "—"
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Buds Popup", NotificationManager.IMPORTANCE_MIN)
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

    companion object {
        const val EXTRA_PREVIEW = "preview"
        private const val CHANNEL_ID = "buds_popup"
        private const val ACTION_BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}
