package com.hogar.guardian

import org.json.JSONObject

/**
 * Las reglas que tu configuras desde el panel. Se guardan tambien en la tablet,
 * asi que siguen aplicandose aunque se quede sin internet.
 */
data class Reglas(
    /** Minutos de uso permitidos al dia. 0 = sin limite. */
    val limiteDiarioMin: Int = 0,
    /** Limite distinto por dia de la semana (1 = lunes ... 7 = domingo). */
    val limitePorDia: Map<Int, Int> = emptyMap(),
    /** Hora a la que la tablet se bloquea por la noche, "20:30". Vacio = sin horario. */
    val horaDormir: String = "",
    /** Hora a la que se vuelve a permitir, "07:00". */
    val horaDespertar: String = "",
    /** Apps que nunca se pueden abrir. */
    val appsBloqueadas: Set<String> = emptySet(),
    /** Si esta activo, SOLO se pueden abrir las apps de la lista permitida. */
    val soloPermitidas: Boolean = false,
    val appsPermitidas: Set<String> = emptySet(),
    /** Minutos al dia por aplicacion concreta. */
    val limitesPorApp: Map<String, Int> = emptyMap(),
    /** Bloqueo que tu activas a mano desde el panel. Manda sobre todo lo demas. */
    val bloqueoManual: Boolean = false,
    /** Pausa toda la vigilancia (por ejemplo, un dia de viaje). */
    val pausado: Boolean = false,
    /** Como se llama quien manda, para los mensajes: "mama", "papa"... */
    val nombreAdulto: String = "mama",
    /** Recado que aparece en la pantalla de bloqueo. Vacio = ninguno. */
    val mensaje: String = "",
    /**
     * Si hay mensaje y palabra clave, se desbloquea escribiendo esa palabra,
     * que esta escondida dentro del texto. Asi hay que leerlo entero.
     */
    val palabraClave: String = "",
    /** Impide instalar apps y entrar en Play Store sin tu permiso. */
    val bloquearInstalaciones: Boolean = true
) {
    /** Limite que toca hoy: el del dia de la semana si existe, si no el general. */
    fun limiteDeHoy(): Int = limitePorDia[Hoy.diaSemana()] ?: limiteDiarioMin

    fun aJson(): String = JSONObject().apply {
        put("limiteDiarioMin", limiteDiarioMin)
        put("limitePorDia", JSONObject().also { o -> limitePorDia.forEach { (k, v) -> o.put(k.toString(), v) } })
        put("horaDormir", horaDormir)
        put("horaDespertar", horaDespertar)
        put("appsBloqueadas", org.json.JSONArray(appsBloqueadas.toList()))
        put("soloPermitidas", soloPermitidas)
        put("appsPermitidas", org.json.JSONArray(appsPermitidas.toList()))
        put("limitesPorApp", JSONObject().also { o -> limitesPorApp.forEach { (k, v) -> o.put(k, v) } })
        put("bloqueoManual", bloqueoManual)
        put("pausado", pausado)
        put("nombreAdulto", nombreAdulto)
        put("mensaje", mensaje)
        put("palabraClave", palabraClave)
        put("bloquearInstalaciones", bloquearInstalaciones)
    }.toString()

    companion object {
        fun desdeJson(s: String?): Reglas {
            if (s.isNullOrBlank()) return Reglas()
            return try {
                val j = JSONObject(s)
                Reglas(
                    limiteDiarioMin = j.optInt("limiteDiarioMin", 0),
                    limitePorDia = j.optJSONObject("limitePorDia").aMapaInt(),
                    horaDormir = j.optString("horaDormir", ""),
                    horaDespertar = j.optString("horaDespertar", ""),
                    appsBloqueadas = j.optJSONArray("appsBloqueadas").aSet(),
                    soloPermitidas = j.optBoolean("soloPermitidas", false),
                    appsPermitidas = j.optJSONArray("appsPermitidas").aSet(),
                    limitesPorApp = j.optJSONObject("limitesPorApp").aMapaString(),
                    bloqueoManual = j.optBoolean("bloqueoManual", false),
                    pausado = j.optBoolean("pausado", false),
                    nombreAdulto = j.optString("nombreAdulto", "mama"),
                    mensaje = j.optString("mensaje", ""),
                    palabraClave = j.optString("palabraClave", ""),
                    bloquearInstalaciones = j.optBoolean("bloquearInstalaciones", true)
                )
            } catch (e: Exception) {
                Reglas()
            }
        }

        /** Convierte lo que llega de Firebase (mapas anidados) en unas Reglas. */
        @Suppress("UNCHECKED_CAST")
        fun desdeMapa(m: Map<*, *>?): Reglas {
            if (m == null) return Reglas()
            fun num(k: String, def: Int = 0) = (m[k] as? Number)?.toInt() ?: def
            fun txt(k: String) = (m[k] as? String) ?: ""
            fun bool(k: String) = (m[k] as? Boolean) ?: false
            fun boolSi(k: String) = (m[k] as? Boolean) ?: true   // por defecto activado
            /**
             * Las listas de apps llegan como lista de nombres de paquete.
             * Se admite tambien el formato de mapa por compatibilidad.
             */
            fun claves(k: String): Set<String> =
                (m[k] as? List<*>)?.mapNotNull { it as? String }?.toSet()
                    ?: (m[k] as? Map<String, Any?>)?.filter { it.value == true }?.keys
                    ?: emptySet()

            val porDia = (m["limitePorDia"] as? Map<String, Any?>)?.mapNotNull { (k, v) ->
                val dia = k.toIntOrNull() ?: return@mapNotNull null
                val min = (v as? Number)?.toInt() ?: return@mapNotNull null
                dia to min
            }?.toMap() ?: emptyMap()

            // Los limites por app vienen como lista de { pkg, min }
            val porApp = (m["limitesPorApp"] as? List<*>)?.mapNotNull { item ->
                val fila = item as? Map<*, *> ?: return@mapNotNull null
                val pkg = fila["pkg"] as? String ?: return@mapNotNull null
                val min = (fila["min"] as? Number)?.toInt() ?: return@mapNotNull null
                pkg to min
            }?.toMap() ?: emptyMap()

            return Reglas(
                limiteDiarioMin = num("limiteDiarioMin"),
                limitePorDia = porDia,
                horaDormir = txt("horaDormir"),
                horaDespertar = txt("horaDespertar"),
                appsBloqueadas = claves("appsBloqueadas"),
                soloPermitidas = bool("soloPermitidas"),
                appsPermitidas = claves("appsPermitidas"),
                limitesPorApp = porApp,
                bloqueoManual = bool("bloqueoManual"),
                pausado = bool("pausado"),
                nombreAdulto = txt("nombreAdulto").ifBlank { "mama" },
                mensaje = txt("mensaje"),
                palabraClave = txt("palabraClave"),
                bloquearInstalaciones = boolSi("bloquearInstalaciones")
            )
        }

        private fun JSONObject?.aMapaInt(): Map<Int, Int> {
            if (this == null) return emptyMap()
            val r = mutableMapOf<Int, Int>()
            keys().forEach { k -> k.toIntOrNull()?.let { r[it] = optInt(k) } }
            return r
        }

        private fun JSONObject?.aMapaString(): Map<String, Int> {
            if (this == null) return emptyMap()
            val r = mutableMapOf<String, Int>()
            keys().forEach { k -> r[k] = optInt(k) }
            return r
        }

        private fun org.json.JSONArray?.aSet(): Set<String> {
            if (this == null) return emptySet()
            return (0 until length()).mapNotNull { optString(it, null) }.toSet()
        }
    }
}

/** Resultado de aplicar las reglas en este instante. */
data class Veredicto(
    val bloquear: Boolean,
    val motivo: String = "",
    /** Minutos que quedan hoy; -1 si no hay limite. */
    val minutosRestantes: Int = -1
)

/**
 * Decide si la tablet debe estar bloqueada ahora mismo.
 * El orden importa: lo que tu mandas a mano pesa mas que cualquier horario.
 */
object MotorReglas {

    /**
     * @param prorrogaHasta momento (en milisegundos) hasta el que se ha regalado
     *        tiempo desde el panel. Mientras dure, no bloquea NI por limite NI por
     *        horario de dormir: si regalas media hora a las 21:00, es media hora de
     *        verdad, no media hora que el horario se come.
     */
    fun evaluar(
        r: Reglas,
        usadoHoyMin: Int,
        extraHoyMin: Int,
        prorrogaHasta: Long = 0L,
        ahoraMs: Long = System.currentTimeMillis()
    ): Veredicto {
        // Lo que mandas a mano pesa mas que cualquier regalo de tiempo
        if (r.bloqueoManual) return Veredicto(true, "Bloqueada por " + r.nombreAdulto)
        if (r.pausado) return Veredicto(false, "", -1)

        // Tiempo regalado: manda sobre el horario y sobre el limite
        val minutosDeProrroga = ((prorrogaHasta - ahoraMs) / 60000L).toInt()
        if (minutosDeProrroga > 0) {
            return Veredicto(false, "", minutosDeProrroga)
        }

        // 1. Horario de dormir
        if (enHorarioDeDormir(r)) {
            return Veredicto(true, "Es hora de descansar", 0)
        }

        // 2. Limite de tiempo diario
        val limite = r.limiteDeHoy()
        if (limite > 0) {
            val total = limite + extraHoyMin
            val restan = total - usadoHoyMin
            if (restan <= 0) {
                return Veredicto(true, "Se acabo el tiempo de hoy", 0)
            }
            return Veredicto(false, "", restan)
        }

        return Veredicto(false, "", -1)
    }

    /** Tiene en cuenta los horarios que cruzan la medianoche, como 21:00 a 07:00. */
    fun enHorarioDeDormir(r: Reglas): Boolean {
        val ini = Hoy.aMinutos(r.horaDormir)
        val fin = Hoy.aMinutos(r.horaDespertar)
        if (ini < 0 || fin < 0) return false
        val ahora = Hoy.minutosDelDia()
        return if (ini <= fin) {
            ahora in ini until fin
        } else {
            ahora >= ini || ahora < fin
        }
    }

    /** Tiendas y instaladores: la puerta por la que entran apps nuevas. */
    val TIENDAS = setOf(
        "com.android.vending",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    /** Decide si una app concreta puede abrirse. */
    fun appPermitida(r: Reglas, paquete: String, usadoAppMin: Int): Pair<Boolean, String> {
        if (r.pausado) return true to ""
        // Suspender Play Store no siempre funciona (el sistema puede negarse),
        // asi que ademas la cerramos al vuelo: la restriccion de instalar ya
        // impide el daño, pero esto evita que se quede mirando la tienda.
        if (r.bloquearInstalaciones && paquete in TIENDAS) {
            return false to "Para instalar algo hay que pedirselo a mama"
        }
        if (paquete in r.appsBloqueadas) return false to "Esta aplicacion no esta permitida"
        if (r.soloPermitidas && paquete !in r.appsPermitidas) {
            return false to "Esta aplicacion no esta en tu lista"
        }
        val lim = r.limitesPorApp[paquete] ?: 0
        if (lim > 0 && usadoAppMin >= lim) {
            return false to "Se acabo el tiempo de esta aplicacion"
        }
        return true to ""
    }
}
