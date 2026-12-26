package com.hogar.guardian

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import kotlin.random.Random

/**
 * Guarda en la propia tablet los datos que no deben perderse ni depender de internet:
 * el PIN, el codigo del dispositivo y las credenciales de Firebase.
 */
object Prefs {
    private const val FILE = "guardian_prefs"
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (deviceId.isEmpty()) deviceId = generarCodigo()
    }

    private fun generarCodigo(): String {
        val abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // sin I, O, 0, 1 para no confundir
        return (1..8).map { abc[Random.nextInt(abc.length)] }.joinToString("")
    }

    var deviceId: String
        get() = sp.getString("device_id", "") ?: ""
        set(v) = sp.edit().putString("device_id", v).apply()

    /** Nombre con el que veras la tablet en el panel. */
    var deviceName: String
        get() = sp.getString("device_name", android.os.Build.MODEL ?: "Tablet") ?: "Tablet"
        set(v) = sp.edit().putString("device_name", v).apply()

    // --- PIN: se guarda cifrado, nunca en claro ---
    private var pinHash: String
        get() = sp.getString("pin_hash", "") ?: ""
        set(v) = sp.edit().putString("pin_hash", v).apply()

    val tienePin: Boolean get() = pinHash.isNotEmpty()

    fun guardarPin(pin: String) {
        pinHash = sha256(pin + deviceId)
    }

    fun comprobarPin(pin: String): Boolean {
        if (pinHash.isEmpty()) return false
        return sha256(pin + deviceId) == pinHash
    }

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }

    // --- Cuenta de Firebase (la misma que usas en el panel) ---
    var cuentaEmail: String
        get() = sp.getString("cuenta_email", "") ?: ""
        set(v) = sp.edit().putString("cuenta_email", v).apply()

    var cuentaPass: String
        get() = sp.getString("cuenta_pass", "") ?: ""
        set(v) = sp.edit().putString("cuenta_pass", v).apply()

    var protegido: Boolean
        get() = sp.getBoolean("protegido", false)
        set(v) = sp.edit().putBoolean("protegido", v).apply()

    // --- Estado del bloqueo, para sobrevivir a un reinicio ---
    var bloqueado: Boolean
        get() = sp.getBoolean("bloqueado", false)
        set(v) = sp.edit().putBoolean("bloqueado", v).apply()

    var motivoBloqueo: String
        get() = sp.getString("motivo", "") ?: ""
        set(v) = sp.edit().putString("motivo", v).apply()

    /** Minutos extra concedidos hoy desde el panel ("premio"). */
    var minutosExtraHoy: Int
        get() = sp.getInt("extra_" + Hoy.fecha(), 0)
        set(v) = sp.edit().putInt("extra_" + Hoy.fecha(), v).apply()

    /**
     * Hasta cuando vale el tiempo regalado desde el panel (en milisegundos).
     * Mientras no se pase de aqui, no se bloquea por horario ni por limite.
     */
    var prorrogaHasta: Long
        get() = sp.getLong("prorroga_hasta", 0L)
        set(v) = sp.edit().putLong("prorroga_hasta", v).apply()

    /**
     * Cuando se desvinculo el servicio de accesibilidad, o 0 si esta bien.
     * Sirve para distinguir una actualizacion de la app (vuelve en segundos)
     * de alguien apagando la vigilancia a mano (no vuelve).
     */
    var accesibilidadCaidaEn: Long
        get() = sp.getLong("acc_caida", 0L)
        set(v) = sp.edit().putLong("acc_caida", v).apply()

    /** Ultimo texto de la cuenta atras, para que el widget pinte algo al instante. */
    var textoContador: String
        get() = sp.getString("texto_contador", "") ?: ""
        set(v) = sp.edit().putString("texto_contador", v).apply()

    /** Reglas en JSON, cacheadas para funcionar aunque no haya internet. */
    var reglasJson: String
        get() = sp.getString("reglas", "") ?: ""
        set(v) = sp.edit().putString("reglas", v).apply()

    /** Marca de tiempo del ultimo comando ya ejecutado, para no repetirlo. */
    var ultimoComandoTs: Long
        get() = sp.getLong("ult_cmd", 0L)
        set(v) = sp.edit().putLong("ult_cmd", v).apply()

    // ---------- Datos del proyecto de Firebase ----------
    // Van aqui, y no dentro del APK, para que la app se pueda compilar en la nube
    // sin tener que meterle ningun archivo secreto. Los pegas una vez en la tablet.

    var fbApiKey: String
        get() = sp.getString("fb_api_key", "") ?: ""
        set(v) = sp.edit().putString("fb_api_key", v).apply()

    var fbAppId: String
        get() = sp.getString("fb_app_id", "") ?: ""
        set(v) = sp.edit().putString("fb_app_id", v).apply()

    var fbProjectId: String
        get() = sp.getString("fb_project_id", "") ?: ""
        set(v) = sp.edit().putString("fb_project_id", v).apply()

    var fbDatabaseUrl: String
        get() = sp.getString("fb_db_url", "") ?: ""
        set(v) = sp.edit().putString("fb_db_url", v).apply()

    val tieneFirebase: Boolean
        get() = fbApiKey.isNotBlank() && fbAppId.isNotBlank() && fbDatabaseUrl.isNotBlank()

    /**
     * Lee el bloque de configuracion tal y como lo copias de la consola de Firebase.
     *
     * Es deliberadamente tolerante: acepta el formato JavaScript (apiKey: "..."),
     * el JSON ("apiKey": "..."), comillas simples, y tambien valores sueltos sin
     * comillas (apiKey: AIza...), que es como llegan si se escriben por cable.
     * Lo que no reconoce lo ignora, asi que puedes pegar el bloque entero.
     *
     * Devuelve true si encontro lo imprescindible.
     */
    fun guardarFirebaseDesdeTexto(texto: String): Boolean {
        fun campo(nombre: String): String {
            // nombre (con o sin comillas), dos puntos, y el valor:
            //   grupo 1 -> entre comillas dobles o simples
            //   grupo 2 -> sin comillas, hasta la coma, el salto de linea o la llave
            val re = Regex(
                "[\"']?" + nombre + "[\"']?\\s*:\\s*" +
                    "(?:[\"']([^\"']+)[\"']|([^,\\n\\r}]+))"
            )
            val m = re.find(texto) ?: return ""
            val conComillas = m.groupValues[1]
            if (conComillas.isNotBlank()) return conComillas.trim()
            return m.groupValues[2].trim().trimEnd(',', ';')
        }

        val api = campo("apiKey")
        val app = campo("appId")
        val proj = campo("projectId")
        var url = campo("databaseURL")
        if (url.isBlank()) url = campo("databaseUrl")

        // Si no pego la databaseURL, la deducimos del projectId (formato habitual)
        if (url.isBlank() && proj.isNotBlank()) {
            url = "https://" + proj + "-default-rtdb.firebaseio.com"
        }

        if (api.isBlank() || app.isBlank() || url.isBlank()) return false

        fbApiKey = api
        fbAppId = app
        fbProjectId = proj
        fbDatabaseUrl = url
        return true
    }
}
