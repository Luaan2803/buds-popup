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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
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
    private var card: LinearLayout? = null
    private var phoneBatteryView: TextView? = null
    private var phoneBatteryBar: View? = null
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
                        showCard(nameOf(device), preview = false)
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
            showCard("Prévia do pop-up", preview = true)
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
        phoneBatteryBar = null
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

    private fun showCard(name: String, preview: Boolean) {
        if (!Settings.canDrawOverlays(this)) return
        dismissCard(immediate = true)

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = glassBackground(dp)
            elevation = dp * 12f
            setPadding((15 * dp).toInt(), (13 * dp).toInt(), (17 * dp).toInt(), (13 * dp).toInt())
        }

        root.addView(BudsCaseIllustrationView(this), LinearLayout.LayoutParams((70 * dp).toInt(), (82 * dp).toInt()))
        val divider = View(this).apply { setBackgroundColor(Color.argb(85, 220, 228, 246)) }
        root.addView(divider, LinearLayout.LayoutParams((1 * dp).toInt(), (62 * dp).toInt()).apply {
            leftMargin = (5 * dp).toInt()
            rightMargin = (13 * dp).toInt()
        })

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val nameView = TextView(this).apply {
            text = name
            textSize = 15f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.rgb(247, 248, 252))
        }
        content.addView(nameView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        content.addView(TextView(this).apply {
            text = if (preview) "PRÉVIA · SEM DADOS DE EXEMPLO" else "CONECTADO AGORA"
            textSize = 8.5f
            letterSpacing = .1f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(155, 191, 228))
            setPadding(0, (4 * dp).toInt(), 0, (9 * dp).toInt())
        })

        val levels = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val phoneCell = batteryCell("FONES", if (preview) null else -1, dp)
        val caseCell = batteryCell("ESTOJO", null, dp)
        phoneBatteryView = phoneCell.first
        phoneBatteryBar = phoneCell.second
        caseBatteryView = caseCell.first
        levels.addView(phoneCell.third, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        levels.addView(caseCell.third, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = (12 * dp).toInt()
        })
        content.addView(levels)
        content.addView(TextView(this).apply {
            text = if (preview) "A prévia usa espaços vazios; os níveis reais entram ao conectar." else "Nível geral informado pelo Android · estojo quando disponível"
            textSize = 8f
            setTextColor(Color.rgb(135, 143, 160))
            setPadding(0, (7 * dp).toInt(), 0, 0)
        })
        root.addView(content, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))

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
                    if (abs(dy) < 10 * dp || view.translationY > view.height * .3f) {
                        dismissCard()
                    } else {
                        view.animate().translationY(0f).setDuration(170).start()
                        handler.postDelayed(dismissRunnable, if (preview) 6000 else 8000)
                    }
                }
            }
            true
        }

        val screenWidth = resources.displayMetrics.widthPixels
        val params = WindowManager.LayoutParams(
            screenWidth - (24 * dp).toInt(),
            (136 * dp).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (22 * dp).toInt()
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
        root.translationY = (28 * dp).toFloat()
        root.animate()
            .scaleX(1.035f)
            .scaleY(1.035f)
            .translationY(0f)
            .alpha(1f)
            .setDuration(430)
            .setInterpolator(OvershootInterpolator(.52f))
            .withEndAction {
                root.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            .start()
        content.alpha = 0f
        content.translationY = (7 * dp).toFloat()
        content.animate().alpha(1f).translationY(0f).setStartDelay(95).setDuration(250).start()
        handler.postDelayed(dismissRunnable, if (preview) 6000 else 8000)
    }

    private fun batteryCell(label: String, initialLevel: Int?, dp: Float): Triple<TextView, View, LinearLayout> {
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(TextView(this).apply {
            text = label
            textSize = 8f
            letterSpacing = .08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(138, 148, 166))
        })
        val value = TextView(this).apply {
            text = initialLevel?.takeIf { it in 0..100 }?.let { "$it%" } ?: "—"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(241, 243, 248))
            setPadding(0, (2 * dp).toInt(), 0, (4 * dp).toInt())
        }
        column.addView(value)
        val track = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.rgb(49, 55, 67))
                cornerRadius = dp * 3f
            }
        }
        val fill = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(135, 201, 255), Color.rgb(182, 171, 255))
            ).apply { cornerRadius = dp * 3f }
            scaleX = if (initialLevel != null && initialLevel in 0..100) initialLevel / 100f else 0f
            pivotX = 0f
            visibility = if (initialLevel != null && initialLevel in 0..100) View.VISIBLE else View.INVISIBLE
        }
        val bar = android.widget.FrameLayout(this).apply {
            addView(track, android.widget.FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (3 * dp).toInt()))
            addView(fill, android.widget.FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (3 * dp).toInt()))
        }
        column.addView(bar)
        return Triple(value, fill, column)
    }

    private fun updateBattery(level: Int) {
        val text = phoneBatteryView ?: return
        val value = level.takeIf { it in 0..100 }
        text.text = value?.let { "$it%" } ?: "—"
        phoneBatteryBar?.let { bar ->
            bar.visibility = if (value == null) View.INVISIBLE else View.VISIBLE
            bar.animate().scaleX((value ?: 0) / 100f).setDuration(240).start()
        }
        caseBatteryView?.text = "—"
    }

    private fun glassBackground(dp: Float) = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Color.rgb(37, 40, 47), Color.rgb(21, 23, 28))
    ).apply {
        cornerRadius = dp * 34f
        setStroke((1 * dp).toInt().coerceAtLeast(1), Color.argb(115, 224, 232, 248))
    }

    private fun dismissCard(immediate: Boolean = false) {
        handler.removeCallbacks(dismissRunnable)
        val view = card ?: return
        card = null
        phoneBatteryView = null
        phoneBatteryBar = null
        caseBatteryView = null
        if (immediate) {
            runCatching { windowManager?.removeView(view) }
            return
        }
        view.animate().scaleX(.88f).scaleY(.88f).translationY(view.height.toFloat())
            .alpha(0f).setDuration(190).withEndAction {
                runCatching { windowManager?.removeView(view) }
            }.start()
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

private class BudsCaseIllustrationView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(42, 0, 0, 0)
        canvas.drawOval(cx - 26 * scale, cy + 27 * scale, cx + 27 * scale, cy + 34 * scale, paint)

        paint.color = Color.rgb(188, 194, 207)
        body.set(cx - 28 * scale, cy - 9 * scale, cx + 28 * scale, cy + 25 * scale)
        canvas.drawRoundRect(body, 13 * scale, 13 * scale, paint)
        paint.color = Color.rgb(239, 242, 248)
        body.set(cx - 27 * scale, cy - 7 * scale, cx + 27 * scale, cy + 22 * scale)
        canvas.drawRoundRect(body, 12 * scale, 12 * scale, paint)
        paint.color = Color.rgb(206, 211, 222)
        canvas.drawRoundRect(cx - 25 * scale, cy - 10 * scale, cx + 25 * scale, cy + 1 * scale, 8 * scale, 8 * scale, paint)
        paint.color = Color.rgb(250, 251, 254)
        canvas.drawRoundRect(cx - 23 * scale, cy - 13 * scale, cx + 23 * scale, cy - 2 * scale, 7 * scale, 7 * scale, paint)
        paint.color = Color.rgb(175, 184, 199)
        canvas.drawRoundRect(cx - 13 * scale, cy + 8 * scale, cx + 13 * scale, cy + 10 * scale, 1 * scale, 1 * scale, paint)

        drawEarbud(canvas, cx - 13 * scale, cy - 23 * scale, scale)
        drawEarbud(canvas, cx + 13 * scale, cy - 23 * scale, scale)
    }

    private fun drawEarbud(canvas: Canvas, x: Float, y: Float, scale: Float) {
        paint.color = Color.rgb(248, 249, 252)
        canvas.drawRoundRect(x - 4 * scale, y - 5 * scale, x + 4 * scale, y + 13 * scale, 4 * scale, 4 * scale, paint)
        canvas.drawCircle(x, y - 4 * scale, 5.3f * scale, paint)
        paint.color = Color.rgb(185, 192, 204)
        canvas.drawCircle(x, y - 4 * scale, 2.1f * scale, paint)
    }
}
