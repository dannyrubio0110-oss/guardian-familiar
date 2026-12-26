package com.hogar.guardian

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

/**
 * Despertador de respaldo: aunque Android duerma el servicio para ahorrar bateria,
 * esto lo vuelve a despertar cada pocos minutos para revisar horarios y limites.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Prefs.init(context)
        if (Prefs.protegido) {
            GuardianService.arrancar(context)
            programar(context)
        }
    }

    companion object {
        private const val CODIGO = 7731
        private const val CADA_MS = 3 * 60 * 1000L // cada 3 minutos

        private fun pending(ctx: Context): PendingIntent {
            val i = Intent(ctx, AlarmReceiver::class.java)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags = flags or PendingIntent.FLAG_IMMUTABLE
            }
            return PendingIntent.getBroadcast(ctx, CODIGO, i, flags)
        }

        fun programar(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val cuando = SystemClock.elapsedRealtime() + CADA_MS
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP, cuando, pending(ctx)
                    )
                } else {
                    am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, cuando, pending(ctx))
                }
            } catch (e: SecurityException) {
                // Algunas versiones piden permiso para alarmas exactas: usamos una normal
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, cuando, pending(ctx))
            }
        }

        fun cancelar(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(pending(ctx))
        }
    }
}
