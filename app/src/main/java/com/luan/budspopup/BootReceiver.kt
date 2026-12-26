package com.luan.budspopup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Religa o serviço quando o celular reinicia. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        try {
            ContextCompat.startForegroundService(context, Intent(context, PopupService::class.java))
        } catch (_: Exception) {
            // Se o sistema bloquear, o usuário abre o app uma vez e o serviço sobe.
        }
    }
}
