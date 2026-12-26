package com.hogar.guardian

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/**
 * Lee del sistema cuanto tiempo se ha usado cada aplicacion.
 * Android ya lleva esta cuenta: aqui solo la consultamos y la resumimos.
 */
object UsoApps {

    /** Milisegundos usados por cada app desde las 00:00 de hoy. */
    fun usoDeHoy(ctx: Context): Map<String, Long> = usoEntre(ctx, Hoy.inicioDelDia(), System.currentTimeMillis())

    fun usoEntre(ctx: Context, desde: Long, hasta: Long): Map<String, Long> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyMap()
        val res = mutableMapOf<String, Long>()
        try {
            // Reconstruimos el uso a partir de los eventos: es mas fiable que
            // queryUsageStats, que algunas marcas redondean de forma rara.
            val eventos = usm.queryEvents(desde, hasta)
            val e = android.app.usage.UsageEvents.Event()
            val abiertas = mutableMapOf<String, Long>()
            while (eventos.hasNextEvent()) {
                eventos.getNextEvent(e)
                when (e.eventType) {
                    // MOVE_TO_FOREGROUND / MOVE_TO_BACKGROUND valen en todas las
                    // versiones; sus equivalentes ACTIVITY_* solo desde Android 10.
                    android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND ->
                        abiertas[e.packageName] = e.timeStamp
                    android.app.usage.UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                        val ini = abiertas.remove(e.packageName)
                        if (ini != null && e.timeStamp > ini) {
                            res[e.packageName] = (res[e.packageName] ?: 0L) + (e.timeStamp - ini)
                        }
                    }
                }
            }
            // Las que siguen abiertas ahora mismo cuentan hasta este instante
            abiertas.forEach { (pkg, ini) ->
                if (hasta > ini) res[pkg] = (res[pkg] ?: 0L) + (hasta - ini)
            }
        } catch (ex: Exception) {
            return emptyMap()
        }
        // Nos quitamos de en medio: el Guardian no cuenta como tiempo de pantalla
        res.remove(ctx.packageName)
        return res.filterValues { it > 1000L }
    }

    /** Total de minutos de pantalla de hoy, sin contar apps del sistema. */
    fun minutosHoy(ctx: Context): Int {
        val uso = usoDeHoy(ctx)
        val pm = ctx.packageManager
        var total = 0L
        uso.forEach { (pkg, ms) ->
            if (!esDelSistema(pm, pkg)) total += ms
        }
        return (total / 60000L).toInt()
    }

    fun minutosDeApp(ctx: Context, paquete: String): Int =
        ((usoDeHoy(ctx)[paquete] ?: 0L) / 60000L).toInt()

    fun esDelSistema(pm: PackageManager, paquete: String): Boolean = try {
        val ai = pm.getApplicationInfo(paquete, 0)
        (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
    } catch (e: Exception) {
        true
    }

    /** Lista de apps que la niña puede abrir, para elegirlas en el panel. */
    fun appsInstaladas(ctx: Context): List<Triple<String, String, Boolean>> {
        val pm = ctx.packageManager
        val lanzables = pm.queryIntentActivities(
            android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0
        )
        return lanzables.mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == ctx.packageName) return@mapNotNull null
            val nombre = ri.loadLabel(pm)?.toString() ?: pkg
            Triple(pkg, nombre, esDelSistema(pm, pkg))
        }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }

    fun nombreDeApp(ctx: Context, paquete: String): String = try {
        ctx.packageManager.getApplicationLabel(
            ctx.packageManager.getApplicationInfo(paquete, 0)
        ).toString()
    } catch (e: Exception) {
        paquete
    }
}
