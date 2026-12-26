package com.luan.budspopup

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        status = TextView(this).apply {
            textSize = 16f
            setPadding(0, 0, 0, pad)
        }
        column.addView(status)

        fun button(label: String, action: () -> Unit) {
            column.addView(
                Button(this).apply {
                    text = label
                    transformationMethod = null
                    setOnClickListener { action() }
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        button("1. Permitir Bluetooth e notificações") { askRuntimePermissions() }
        button("2. Permitir aparecer sobre outros apps") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        button("3. Tirar a restrição de bateria") {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        button("4. Iniciar o serviço") { launchService(test = false) }
        button("Testar o pop-up") { launchService(test = true) }

        column.addView(
            TextView(this).apply {
                textSize = 14f
                setPadding(0, pad, 0, 0)
                text = "No HyperOS (Poco), faça também: Configurações > Apps > Gerenciar apps > " +
                    "Buds Popup > ligar \"Inicialização automática\" e deixar a economia de bateria " +
                    "em \"Sem restrições\". Sem isso o sistema mata o serviço em segundo plano.\n\n" +
                    "Depois abra o case dos fones: o card aparece quando eles reconectam."
            }
        )

        setContentView(ScrollView(this).apply { addView(column) })
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    private fun hasBluetoothPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun askRuntimePermissions() {
        val wanted = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) wanted += Manifest.permission.BLUETOOTH_CONNECT
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        if (wanted.isNotEmpty()) ActivityCompat.requestPermissions(this, wanted.toTypedArray(), 1)
    }

    private fun refreshStatus() {
        fun mark(ok: Boolean) = if (ok) "OK ✅" else "pendente ❌"
        status.text = "Bluetooth: ${mark(hasBluetoothPermission())}\n" +
            "Aparecer sobre outros apps: ${mark(Settings.canDrawOverlays(this))}"
    }

    private fun launchService(test: Boolean) {
        if (!hasBluetoothPermission()) {
            Toast.makeText(this, "Faltou a permissão de Bluetooth (passo 1).", Toast.LENGTH_LONG).show()
            return
        }
        if (test && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Faltou a permissão do passo 2.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, PopupService::class.java).putExtra("test", test)
            )
            if (!test) Toast.makeText(this, "Serviço iniciado.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Não consegui iniciar: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
