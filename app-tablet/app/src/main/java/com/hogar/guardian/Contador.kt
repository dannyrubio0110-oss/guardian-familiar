package com.hogar.guardian

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * La cuenta atras que Anto ve en la pantalla de inicio.
 *
 * Es a proposito muy simple: un texto y nada mas. Un widget que se repinta
 * cada pocos segundos gastaria bateria y pondria la tablet lenta, asi que
 * solo se refresca cuando el servicio ya ha hecho sus cuentas (cada medio
 * minuto) y unicamente si el texto ha cambiado de verdad.
 */
object Contador {

    private var ultimoTexto = ""
    private var ultimoAviso = false

    /** Lo llama el servicio en cada repaso. */
    fun actualizar(ctx: Context, v: Veredicto) {
        val texto = frase(v)
        val poco = !v.bloquear && v.minutosRestantes in 1..10
        if (texto == ultimoTexto && poco == ultimoAviso) return
        ultimoTexto = texto
        ultimoAviso = poco
        Prefs.textoContador = texto
        pintar(ctx, texto, poco, v.bloquear)
    }

    private fun frase(v: Veredicto): String {
        if (v.bloquear) return "Bloqueada"
        val m = v.minutosRestantes
        if (m < 0) return "Tiempo libre"
        if (m == 0) return "Sin tiempo"
        if (m < 60) return m.toString() + " min"
        val h = m / 60
        val r = m % 60
        return if (r == 0) h.toString() + " h" else h.toString() + " h " + r
    }

    private fun pintar(ctx: Context, texto: String, poco: Boolean, bloqueada: Boolean) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            val quien = ComponentName(ctx, ContadorWidget::class.java)
            val ids = mgr.getAppWidgetIds(quien)
            if (ids.isEmpty()) return

            val rv = RemoteViews(ctx.packageName, R.layout.widget_contador)
            rv.setTextViewText(R.id.wTiempo, texto)
            rv.setTextViewText(
                R.id.wPie,
                if (bloqueada) "toca para ver" else "de pantalla"
            )
            val color = when {
                bloqueada -> ctx.getColor(R.color.rosa_fuerte)
                poco -> ctx.getColor(R.color.naranja_aviso)
                else -> ctx.getColor(R.color.rosa_texto)
            }
            rv.setTextColor(R.id.wTiempo, color)

            val abrir = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.wRaiz, abrir)
            mgr.updateAppWidget(ids, rv)
        } catch (e: Exception) {
            // Un widget que falla no puede tumbar la vigilancia
        }
    }

    /** Fuerza un repintado, por ejemplo al colocar el widget por primera vez. */
    fun refrescar(ctx: Context) {
        ultimoTexto = ""
        ultimoAviso = false
        val guardado = Prefs.textoContador
        pintar(ctx, guardado.ifBlank { "--" }, false, Prefs.bloqueado)
    }
}

/** El enganche que Android necesita para poder colocar el widget. */
class ContadorWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Prefs.init(ctx)
        Contador.refrescar(ctx)
    }
}
