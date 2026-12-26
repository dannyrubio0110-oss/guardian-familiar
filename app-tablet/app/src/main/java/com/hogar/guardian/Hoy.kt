package com.hogar.guardian

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Utilidades de fecha y hora, en la zona horaria de la tablet. */
object Hoy {
    fun fecha(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun hora(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    /** Minutos transcurridos desde medianoche. */
    fun minutosDelDia(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** Convierte "20:30" en 1230 minutos. Devuelve -1 si el texto no vale. */
    fun aMinutos(hhmm: String?): Int {
        if (hhmm.isNullOrBlank()) return -1
        val p = hhmm.split(":")
        if (p.size != 2) return -1
        val h = p[0].toIntOrNull() ?: return -1
        val m = p[1].toIntOrNull() ?: return -1
        if (h !in 0..23 || m !in 0..59) return -1
        return h * 60 + m
    }

    /** Milisegundos desde las 00:00 de hoy. */
    fun inicioDelDia(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** Dia de la semana: 1 = lunes ... 7 = domingo. */
    fun diaSemana(): Int {
        val d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return if (d == Calendar.SUNDAY) 7 else d - 1
    }
}
