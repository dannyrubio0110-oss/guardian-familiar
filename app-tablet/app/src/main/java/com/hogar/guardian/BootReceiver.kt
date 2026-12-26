package com.hogar.guardian

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Vuelve a poner el Guardian en marcha cuando se enciende la tablet
 * o cuando se actualiza la app. Si estaba bloqueada, sigue bloqueada.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.LOCKED_BOOT_COMPLETED",
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Prefs.init(context)
                if (Prefs.protegido) {
                    GuardianService.arrancar(context)
                }
            }
        }
    }
}
