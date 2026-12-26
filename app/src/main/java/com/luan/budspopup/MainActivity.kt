package com.luan.budspopup

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private lateinit var permissionRows: List<Pair<TextView, () -> Boolean>>
    private lateinit var serviceButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 10, 15)
        window.navigationBarColor = Color.rgb(8, 10, 15)
        window.decorView.systemUiVisibility = 0

        val gap = dp(12)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(30))
            background = solid(Color.rgb(8, 10, 15), 0)
        }

        page.addView(makeHeader(), matchWrap())
        page.addView(makeHero(), matchWrap().apply { topMargin = dp(24) })

        page.addView(sectionTitle("CONFIGURAÇÃO", "Permissões do pop-up"), matchWrap().apply {
            topMargin = dp(28)
            bottomMargin = dp(10)
        })

        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val bluetoothRow = addPermissionRow(rows, "01", "Bluetooth e notificações", "Detectar os fones e manter o serviço", "◉", ::askRuntimePermissions) {
            hasBluetoothPermission() && hasNotificationPermission()
        }
        val overlayRow = addPermissionRow(rows, "02", "Aparecer sobre outros apps", "Mostrar o card por cima da tela", "▱", ::openOverlaySettings) {
            Settings.canDrawOverlays(this)
        }
        val batteryRow = addPermissionRow(rows, "03", "Bateria sem restrições", "Evitar que o HyperOS encerre o serviço", "ϟ", ::openBatterySettings) {
            isIgnoringBatteryRestrictions()
        }
        addPermissionRow(rows, "04", "Inicialização automática", "Ative esta opção nas configurações do Poco", "↻", ::openAppSettings) {
            false
        }
        permissionRows = listOf(bluetoothRow, overlayRow, batteryRow)
        page.addView(rows, matchWrap())

        serviceButton = Button(this).apply {
            text = "Ativar o pop-up"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(Color.rgb(12, 13, 18))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(153, 223, 255), Color.rgb(185, 168, 255))
            ).apply { cornerRadius = dp(18).toFloat() }
            elevation = dp(4).toFloat()
            setOnClickListener { startOrStopService() }
        }
        page.addView(serviceButton, matchWrap().apply {
            topMargin = dp(20)
            height = dp(54)
        })

        val testButton = Button(this).apply {
            text = "Visualizar animação"
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.rgb(235, 237, 244))
            background = bordered(Color.rgb(18, 21, 29), Color.rgb(55, 62, 77), 18)
            setOnClickListener { launchPreview() }
        }
        page.addView(testButton, matchWrap().apply {
            topMargin = dp(10)
            height = dp(50)
        })

        page.addView(
            TextView(this).apply {
                text = "BATERIA"
                textSize = 11f
                letterSpacing = .12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(131, 140, 159))
                setPadding(0, dp(22), 0, dp(6))
            }, matchWrap()
        )
        page.addView(
            TextView(this).apply {
                text = "Mostramos apenas os níveis que o Android informar. Se ele trouxer uma porcentagem geral, ela aparece como bateria dos fones; a do estojo ou cada lado pode ficar indisponível."
                textSize = 12f
                setLineSpacing(dp(3).toFloat(), 1f)
                setTextColor(Color.rgb(151, 158, 173))
                background = bordered(Color.rgb(15, 18, 25), Color.rgb(34, 40, 51), 16)
                setPadding(dp(15), dp(13), dp(15), dp(13))
            }, matchWrap()
        )

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(page)
        }
        setContentView(scroll)
        refreshStatus()
        animateEntrance(page)
    }

    override fun onResume() {
        super.onResume()
        if (::permissionRows.isInitialized) refreshStatus()
    }

    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    private fun makeHeader(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val icon = ImageView(this@MainActivity).apply {
            setImageResource(R.drawable.ic_buds_popup_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        addView(icon, LinearLayout.LayoutParams(dp(46), dp(46)))
        val labels = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            addView(TextView(this@MainActivity).apply {
                text = "Buds Popup"
                textSize = 23f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(244, 246, 252))
            })
            addView(TextView(this@MainActivity).apply {
                text = "CONEXÃO, NUM TOQUE"
                textSize = 10f
                letterSpacing = .13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(143, 154, 179))
                setPadding(0, dp(3), 0, 0)
            })
        }
        addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(this@MainActivity).apply {
            text = "BETA"
            textSize = 9f
            letterSpacing = .08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(192, 207, 255))
            background = bordered(Color.rgb(24, 29, 43), Color.rgb(61, 72, 105), 20)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        })
    }

    private fun makeHero(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(26, 31, 44), Color.rgb(16, 19, 27))
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.rgb(50, 58, 76))
        }
        setPadding(dp(18), dp(17), dp(18), dp(17))

        addView(TextView(this@MainActivity).apply {
            text = "SEU CARD ESTÁ PRONTO?"
            textSize = 10f
            letterSpacing = .14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(148, 161, 189))
        })
        addView(TextView(this@MainActivity).apply {
            text = "Abra o estojo. O pop-up aparece quando os fones conectarem."
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(Color.rgb(238, 241, 249))
            setPadding(0, dp(8), 0, dp(13))
        })
        addView(TextView(this@MainActivity).apply {
            text = "●   ANIMAÇÃO ATIVA   ·   DESLIZE PARA BAIXO PARA FECHAR"
            textSize = 9f
            letterSpacing = .045f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(164, 210, 255))
            background = bordered(Color.rgb(20, 26, 38), Color.rgb(46, 62, 86), 18)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        })
    }

    private fun sectionTitle(kicker: String, title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(this@MainActivity).apply {
            text = kicker
            textSize = 10f
            letterSpacing = .13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(133, 145, 167))
        })
        addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(240, 242, 248))
            setPadding(0, dp(4), 0, 0)
        })
    }

    private fun addPermissionRow(
        parent: LinearLayout,
        number: String,
        title: String,
        detail: String,
        icon: String,
        action: () -> Unit,
        isReady: () -> Boolean
    ): Pair<TextView, () -> Boolean> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bordered(Color.rgb(16, 19, 27), Color.rgb(37, 43, 55), 17)
            setPadding(dp(13), dp(12), dp(12), dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        val iconView = TextView(this).apply {
            text = icon
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(191, 203, 255))
            background = bordered(Color.rgb(28, 34, 48), Color.rgb(48, 58, 78), 13)
        }
        row.addView(iconView, LinearLayout.LayoutParams(dp(42), dp(42)))
        val copy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, dp(6), 0)
            addView(TextView(this@MainActivity).apply {
                text = "$number   $title"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(231, 234, 242))
            })
            addView(TextView(this@MainActivity).apply {
                text = detail
                textSize = 10f
                setTextColor(Color.rgb(137, 146, 163))
                setPadding(0, dp(4), 0, 0)
            })
        }
        row.addView(copy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val state = TextView(this).apply {
            textSize = 9f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        row.addView(state, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        parent.addView(row, matchWrap().apply { bottomMargin = dp(8) })
        return state to isReady
    }

    private fun refreshStatus() {
        if (!::permissionRows.isInitialized) return
        permissionRows.forEach { (view, ready) ->
            val okay = runCatching(ready).getOrDefault(false)
            view.text = if (okay) "OK" else "AJUSTAR"
            view.setTextColor(if (okay) Color.rgb(169, 239, 202) else Color.rgb(228, 198, 143))
            view.background = bordered(
                if (okay) Color.rgb(20, 39, 34) else Color.rgb(40, 34, 25),
                if (okay) Color.rgb(47, 88, 67) else Color.rgb(86, 67, 42),
                16
            )
        }
        val active = BudsPopupState.running
        serviceButton.text = if (active) "Desativar o pop-up" else "Ativar o pop-up"
    }

    private fun hasBluetoothPermission(): Boolean = Build.VERSION.SDK_INT < 31 ||
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun hasNotificationPermission(): Boolean = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun isIgnoringBatteryRestrictions(): Boolean = Build.VERSION.SDK_INT < 23 ||
        (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    private fun askRuntimePermissions() {
        val wanted = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31 && !hasBluetoothPermission()) wanted += Manifest.permission.BLUETOOTH_CONNECT
        if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission()) wanted += Manifest.permission.POST_NOTIFICATIONS
        if (wanted.isNotEmpty()) ActivityCompat.requestPermissions(this, wanted.toTypedArray(), 1)
        else Toast.makeText(this, "Permissões já liberadas.", Toast.LENGTH_SHORT).show()
    }

    private fun openOverlaySettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun openBatterySettings() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        Toast.makeText(this, "No HyperOS, procure por Inicialização automática.", Toast.LENGTH_LONG).show()
    }

    private fun startOrStopService() {
        if (BudsPopupState.running) {
            stopService(Intent(this, PopupService::class.java))
            refreshStatus()
            return
        }
        if (!hasBluetoothPermission()) {
            askRuntimePermissions()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Libere a opção de aparecer sobre outros apps.", Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        try {
            ContextCompat.startForegroundService(this, Intent(this, PopupService::class.java))
            Toast.makeText(this, "Pop-up ativado.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Não consegui ativar: ${e.message}", Toast.LENGTH_LONG).show()
        }
        refreshStatus()
    }

    private fun launchPreview() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Libere primeiro a opção de aparecer sobre outros apps.", Toast.LENGTH_LONG).show()
            openOverlaySettings()
            return
        }
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, PopupService::class.java).putExtra(PopupService.EXTRA_PREVIEW, true)
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Não consegui abrir a prévia: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun animateEntrance(view: View) {
        view.alpha = 0f
        view.translationY = dp(14).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(380)
            .setInterpolator(DecelerateInterpolator(1.4f)).start()
    }

    private fun solid(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun bordered(fill: Int, stroke: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()
}
