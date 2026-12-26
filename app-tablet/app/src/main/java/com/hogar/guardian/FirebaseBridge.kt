package com.hogar.guardian

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener

/**
 * El puente entre la tablet y tu telefono.
 *
 * Mantiene una conexion abierta con Firebase, asi que tus ordenes llegan en
 * menos de un segundo. Si se cae internet, la tablet sigue aplicando las ultimas
 * reglas que guardo, y cuando vuelve la conexion se pone al dia sola.
 */
object FirebaseBridge {

    private const val TAG = "GuardianBridge"

    private var ctx: Context? = null
    private var db: FirebaseDatabase? = null
    private var auth: FirebaseAuth? = null
    private var raiz: DatabaseReference? = null
    private var escuchandoConfig = false
    private var escuchandoCmd = false

    /** Se avisa al servicio cuando cambian las reglas o llega una orden. */
    var alCambiarReglas: ((Reglas) -> Unit)? = null
    var alLlegarOrden: ((String, Long) -> Unit)? = null

    @Volatile var conectado = false
        private set

    /**
     * Arranca Firebase con los datos que pegaste en la pantalla de configuracion.
     *
     * No usamos google-services.json a proposito: asi el APK no lleva dentro nada
     * de tu proyecto y se puede compilar en cualquier sitio, incluso en la nube.
     */
    fun init(context: Context) {
        val app = context.applicationContext
        ctx = app
        if (!Prefs.tieneFirebase) {
            Log.w(TAG, "Todavia no has pegado la configuracion de Firebase")
            return
        }
        try {
            val opciones = FirebaseOptions.Builder()
                .setApiKey(Prefs.fbApiKey)
                .setApplicationId(Prefs.fbAppId)
                .setDatabaseUrl(Prefs.fbDatabaseUrl)
                .setProjectId(Prefs.fbProjectId)
                .build()

            val fa = try {
                FirebaseApp.getInstance()
            } catch (e: IllegalStateException) {
                FirebaseApp.initializeApp(app, opciones)
            }
            if (fa == null) {
                Log.e(TAG, "No se pudo iniciar Firebase con esos datos")
                return
            }

            val d = FirebaseDatabase.getInstance(fa, Prefs.fbDatabaseUrl)
            // Guarda los datos en disco: sobreviven a cortes de internet y reinicios
            try { d.setPersistenceEnabled(true) } catch (e: Exception) { /* ya estaba */ }
            db = d
            auth = FirebaseAuth.getInstance(fa)
        } catch (e: Exception) {
            Log.e(TAG, "Firebase mal configurado: revisa los datos pegados", e)
        }
    }

    /**
     * Vuelve a arrancar Firebase despues de cambiar los datos del proyecto.
     * Hace falta porque FirebaseApp solo se puede configurar una vez por proceso.
     */
    fun reiniciar(context: Context) {
        try {
            FirebaseApp.getInstance().delete()
        } catch (e: Exception) { /* no habia ninguna, perfecto */ }
        db = null
        auth = null
        raiz = null
        escuchandoConfig = false
        escuchandoCmd = false
        conectado = false
        init(context)
    }

    /** Entra con tu cuenta y engancha los avisos. Se puede llamar varias veces sin problema. */
    fun conectar(alEstar: (() -> Unit)? = null) {
        val email = Prefs.cuentaEmail
        val pass = Prefs.cuentaPass
        if (email.isBlank() || pass.isBlank()) {
            Log.w(TAG, "Sin cuenta configurada todavia")
            return
        }
        val auth = this.auth
        if (auth == null) {
            Log.w(TAG, "Firebase sin arrancar: falta la configuracion del proyecto")
            return
        }
        val yaDentro = auth.currentUser
        if (yaDentro != null) {
            preparar(yaDentro.uid)
            alEstar?.invoke()
            return
        }
        auth.signInWithEmailAndPassword(email, pass)
            .addOnSuccessListener { res ->
                val uid = res.user?.uid ?: return@addOnSuccessListener
                preparar(uid)
                alEstar?.invoke()
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "No se pudo entrar con la cuenta", e)
            }
    }

    private fun preparar(uid: String) {
        val d = db ?: return
        val ref = d.getReference("u").child(uid).child("devices").child(Prefs.deviceId)
        raiz = ref

        // Si la tablet pierde la conexion, el panel lo vera al momento
        ref.child("state").child("online").onDisconnect().setValue(false)
        ref.child("state").child("lastSeen").onDisconnect().setValue(ServerValue.TIMESTAMP)

        ref.child("name").setValue(Prefs.deviceName)
        ref.child("state").child("online").setValue(true)
        conectado = true

        escucharConfig(ref)
        escucharOrdenes(ref)
    }

    private fun escucharConfig(ref: DatabaseReference) {
        if (escuchandoConfig) return
        escuchandoConfig = true
        ref.child("config").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snap: DataSnapshot) {
                val mapa = snap.value as? Map<*, *>
                val reglas = Reglas.desdeMapa(mapa)
                Prefs.reglasJson = reglas.aJson()   // copia local por si se cae internet
                alCambiarReglas?.invoke(reglas)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Error leyendo la configuracion: " + error.message)
            }
        })
    }

    private fun escucharOrdenes(ref: DatabaseReference) {
        if (escuchandoCmd) return
        escuchandoCmd = true
        ref.child("cmd").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snap: DataSnapshot) {
                val accion = snap.child("action").getValue(String::class.java) ?: return
                val ts = snap.child("ts").getValue(Long::class.java) ?: 0L
                if (ts <= Prefs.ultimoComandoTs) return   // ya la habiamos ejecutado
                Prefs.ultimoComandoTs = ts
                val valor = snap.child("value").getValue(Long::class.java) ?: 0L
                alLlegarOrden?.invoke(accion, valor)
                ref.child("cmd").child("done").setValue(ServerValue.TIMESTAMP)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Error leyendo ordenes: " + error.message)
            }
        })
    }

    // ---------- Lo que la tablet le cuenta al panel ----------

    fun publicarEstado(
        bloqueada: Boolean,
        motivo: String,
        bateria: Int,
        cargando: Boolean,
        appActual: String,
        nombreApp: String,
        usadoHoyMin: Int,
        restantesMin: Int
    ) {
        val ref = raiz ?: return
        val estado = mapOf(
            "online" to true,
            "locked" to bloqueada,
            "lockReason" to motivo,
            "battery" to bateria,
            "charging" to cargando,
            "currentApp" to appActual,
            "currentAppName" to nombreApp,
            "usedTodayMin" to usadoHoyMin,
            "remainingMin" to restantesMin,
            "extraTodayMin" to Prefs.minutosExtraHoy,
            "lastSeen" to ServerValue.TIMESTAMP
        )
        ref.child("state").updateChildren(estado)
    }

    /**
     * Sube el desglose de uso del dia.
     * Va como lista de objetos y no como mapa: los nombres de paquete llevan
     * puntos, y Firebase no los admite dentro de una clave.
     */
    fun publicarUso(usoMs: Map<String, Long>, nombres: Map<String, String>) {
        val ref = raiz ?: return
        val dia = ref.child("usage").child(Hoy.fecha())
        val lista = usoMs.filterValues { it >= 60_000L }
            .map { (pkg, ms) ->
                mapOf(
                    "pkg" to pkg,
                    "name" to (nombres[pkg] ?: pkg),
                    "min" to (ms / 60000L).toInt()
                )
            }
            .sortedByDescending { it["min"] as Int }
        dia.child("apps").setValue(lista)
        dia.child("totalMin").setValue(lista.sumOf { it["min"] as Int })
        dia.child("updated").setValue(ServerValue.TIMESTAMP)
    }

    /** Lista de apps instaladas, para que puedas elegirlas desde el panel. */
    fun publicarAppsInstaladas(apps: List<Triple<String, String, Boolean>>) {
        val ref = raiz ?: return
        val lista = apps.map { (pkg, nombre, sistema) ->
            mapOf("pkg" to pkg, "name" to nombre, "system" to sistema)
        }
        ref.child("apps").setValue(lista)
    }

    private fun evento(tipo: String, texto: String) {
        val ref = raiz ?: return
        ref.child("events").push().setValue(
            mapOf(
                "type" to tipo,
                "text" to texto,
                "ts" to ServerValue.TIMESTAMP
            )
        )
    }

    fun avisarIntentoDesactivar() =
        evento("alerta", "Han intentado desactivar el Guardian en la tablet")

    fun avisarIntentoFallido() =
        evento("alerta", "Varios intentos fallidos de PIN en la pantalla de bloqueo")

    fun avisarAppBloqueada(nombre: String) =
        evento("info", "Se ha intentado abrir una app no permitida: " + nombre)

    fun avisarDesbloqueoLocal() {
        evento("info", "Desbloqueo con PIN en la propia tablet")
        // Levantamos tambien el bloqueo manual para que no se vuelva a aplicar solo
        raiz?.child("config")?.child("bloqueoManual")?.setValue(false)
    }

    fun avisarBloqueo(motivo: String) = evento("info", "Tablet bloqueada: " + motivo)

    /**
     * Anto ha leido tu recado y ha acertado el codigo. Se borra del panel
     * para que el mismo mensaje no vuelva a salir en el siguiente bloqueo.
     */
    fun avisarRecadoLeido() {
        evento("info", "Anto leyo tu mensaje y escribio el codigo")
        raiz?.child("config")?.child("mensaje")?.setValue("")
        raiz?.child("config")?.child("palabraClave")?.setValue("")
    }

    /** Guarda los minutos extra concedidos para que el panel los vea. */
    fun publicarExtra(min: Int) {
        raiz?.child("state")?.child("extraTodayMin")?.setValue(min)
    }
}
