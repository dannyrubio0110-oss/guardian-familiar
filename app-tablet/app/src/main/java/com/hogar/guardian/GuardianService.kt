package com.hogar.guardian

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * El servicio que no se apaga nunca.
 *
 * Cada medio minuto repasa las reglas, decide si la tablet debe estar bloqueada
 * y le cuenta al panel como va todo. Tambien recibe tus ordenes al instante.
 */
class GuardianService : Service() {

    private val hilo = Handler(Looper.getMainLooper())
    private var reglas = Reglas()
    private var ultimaPublicacionUso = 0L
    private var ultimaPublicacionApps = 0L

    /** Lista de apps de la tablet. Consultarla es lento, asi que se guarda. */
    private var appsDelUsuario: List<String> = emptyList()

    private val revision = object : Runnable {
        override fun run() {
            try {
                revisar()
            } catch (e: Exception) {
                // nunca dejamos morir el bucle
            }
            hilo.postDelayed(this, INTERVALO_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        crearCanal()
        ponerEnPrimerPlano("Proteccion activa")

        reglas = Reglas.desdeJson(Prefs.reglasJson)

        FirebaseBridge.init(this)
        FirebaseBridge.alCambiarReglas = { nuevas ->
            reglas = nuevas
            revisar()
        }
        FirebaseBridge.alLlegarOrden = { accion, valor -> ejecutarOrden(accion, valor) }
        FirebaseBridge.conectar {
            // Al entrar, mandamos la lista de apps para que puedas elegirlas en el panel
            publicarApps()
        }

        androidx.core.content.ContextCompat.registerReceiver(
            this,
            pantallaReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Si la tablet se reinicio estando bloqueada, sigue bloqueada
        if (Prefs.bloqueado) {
            Bloqueo.mostrar(this, Prefs.motivoBloqueo.ifBlank { "Tablet bloqueada" })
        }

        AlarmReceiver.programar(this)
        hilo.post(revision)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Prefs.protegido = true
        FirebaseBridge.conectar()
        return START_STICKY
    }

    override fun onDestroy() {
        hilo.removeCallbacks(revision)
        try { unregisterReceiver(pantallaReceiver) } catch (e: Exception) { }
        // Si nos matan y la proteccion sigue activa, pedimos volver
        if (Prefs.protegido) {
            AlarmReceiver.programar(this)
            try { arrancar(this) } catch (e: Exception) { }
        }
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (Prefs.protegido) arrancar(this)
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------- El repaso periodico ----------

    private fun revisar() {
        val usadoMin = if (Permisos.tieneAccesoAlUso(this)) UsoApps.minutosHoy(this) else 0
        val v = MotorReglas.evaluar(
            reglas, usadoMin, Prefs.minutosExtraHoy, Prefs.prorrogaHasta
        )

        if (v.bloquear && !Bloqueo.activo) {
            val extra = if (v.minutosRestantes == 0) "El tiempo se renueva mañana" else ""
            Bloqueo.recado = reglas.mensaje
            Bloqueo.palabraClave = reglas.palabraClave
            Bloqueo.mostrar(this, v.motivo, extra)
            Dueno.barraDeEstado(this, true)
            AdminReceiver.apagarPantalla(this)
            FirebaseBridge.avisarBloqueo(v.motivo)
        } else if (!v.bloquear && Bloqueo.activo) {
            Bloqueo.ocultar()
            Dueno.barraDeEstado(this, false)
        } else if (v.bloquear && Bloqueo.activo && v.motivo != Bloqueo.motivoActual) {
            Bloqueo.mostrar(this, v.motivo)
        }

        // En modo fuerte, las apps prohibidas se apagan de verdad en vez de taparse
        aplicarApagadoDeApps()
        aplicarPermisoDeInstalar()
        vigilarLaAccesibilidad()

        // La cuenta atras se ve siempre al bajar las notificaciones
        ponerEnPrimerPlano(textoCuentaAtras(v))
        Contador.actualizar(this, v)

        publicarEstado(usadoMin, v)

        val ahora = System.currentTimeMillis()
        if (ahora - ultimaPublicacionUso > 2 * 60 * 1000L) {
            ultimaPublicacionUso = ahora
            publicarUso()
        }
        if (ahora - ultimaPublicacionApps > 6 * 60 * 60 * 1000L) {
            publicarApps()
        }
    }

    /**
     * Solo cuando somos dueños de la tablet. Calcula que apps deben quedarse
     * dormidas segun tus reglas y se lo pide a Android.
     */
    /**
     * Si la accesibilidad se cayo y no ha vuelto en un minuto, no fue una
     * actualizacion: alguien la ha apagado. Entonces si te avisamos.
     */
    private fun vigilarLaAccesibilidad() {
        if (!Prefs.protegido) return

        // Se mira el estado real, no si nos avisaron de la caida: apagar la
        // accesibilidad desde los Ajustes no siempre pasa por onUnbind.
        if (Permisos.accesibilidadActiva(this)) {
            Prefs.accesibilidadCaidaEn = 0L
            return
        }

        val caida = Prefs.accesibilidadCaidaEn
        when {
            // -1 significa "ya te avise de esto"; no repetimos hasta que vuelva
            caida == -1L -> return
            // Primera vez que la vemos caida: anotamos la hora y damos margen,
            // porque una actualizacion de la app la tumba unos segundos
            caida == 0L -> Prefs.accesibilidadCaidaEn = System.currentTimeMillis()
            System.currentTimeMillis() - caida > 60_000L -> {
                Prefs.accesibilidadCaidaEn = -1L
                FirebaseBridge.avisarIntentoDesactivar()
            }
        }
    }

    /**
     * Instalar apps solo con tu permiso. En modo mantenimiento se levanta,
     * para que tu puedas instalar lo que quieras sin pelearte con tu propia app.
     */
    private var ultimoPermisoInstalar: Boolean? = null

    private fun aplicarPermisoDeInstalar() {
        val permitir = reglas.pausado || !reglas.bloquearInstalaciones
        if (ultimoPermisoInstalar == permitir) return   // no repetir trabajo cada 30 s
        ultimoPermisoInstalar = permitir
        Dueno.instalarApps(this, permitir)
    }

    private fun aplicarApagadoDeApps() {
        if (!Dueno.activo(this)) return
        try {
            if (appsDelUsuario.isEmpty()) refrescarListaDeApps()

            val prohibidas = if (reglas.soloPermitidas) {
                appsDelUsuario.filter { it !in reglas.appsPermitidas }
            } else {
                appsDelUsuario.filter { it in reglas.appsBloqueadas }
            }
            Dueno.suspender(this, prohibidas)
        } catch (e: Exception) {
            // si algo falla seguimos con la proteccion normal
        }
    }

    private fun publicarEstado(usadoMin: Int, v: Veredicto) {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val nivel = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val estadoBat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val estadoCarga = estadoBat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val cargando = estadoCarga == BatteryManager.BATTERY_STATUS_CHARGING ||
            estadoCarga == BatteryManager.BATTERY_STATUS_FULL

        val pkg = WatchService.appEnPantalla
        FirebaseBridge.publicarEstado(
            bloqueada = Bloqueo.activo,
            motivo = if (Bloqueo.activo) Bloqueo.motivoActual else "",
            bateria = nivel,
            cargando = cargando,
            appActual = pkg,
            nombreApp = if (pkg.isBlank()) "" else UsoApps.nombreDeApp(this, pkg),
            usadoHoyMin = usadoMin,
            restantesMin = v.minutosRestantes
        )
    }

    private fun publicarUso() {
        if (!Permisos.tieneAccesoAlUso(this)) return
        val uso = UsoApps.usoDeHoy(this)
        val nombres = uso.keys.associateWith { UsoApps.nombreDeApp(this, it) }
        FirebaseBridge.publicarUso(uso, nombres)
    }

    private fun publicarApps() {
        ultimaPublicacionApps = System.currentTimeMillis()
        try {
            val todas = UsoApps.appsInstaladas(this)
            appsDelUsuario = todas.filter { !it.third }.map { it.first }
            FirebaseBridge.publicarAppsInstaladas(todas)
        } catch (e: Exception) { }
    }

    /** Solo la lista, sin subirla al panel. */
    private fun refrescarListaDeApps() {
        try {
            appsDelUsuario = UsoApps.appsInstaladas(this)
                .filter { !it.third }
                .map { it.first }
        } catch (e: Exception) { }
    }

    // ---------- Tus ordenes desde el panel ----------

    private fun ejecutarOrden(accion: String, valor: Long) {
        when (accion) {
            "lock" -> {
                Bloqueo.recado = reglas.mensaje
                Bloqueo.palabraClave = reglas.palabraClave
                Bloqueo.mostrar(this, "Bloqueada por " + reglas.nombreAdulto)
                AdminReceiver.apagarPantalla(this)
            }
            "unlock" -> Bloqueo.ocultar()
            "grant_time" -> {
                val min = valor.toInt()
                Prefs.minutosExtraHoy = Prefs.minutosExtraHoy + min
                // Y ademas una prorroga real desde ahora, que tapa tambien
                // la hora de dormir: si regalas 30 min a las 21:00, son 30 min.
                val desde = maxOf(System.currentTimeMillis(), Prefs.prorrogaHasta)
                Prefs.prorrogaHasta = desde + min * 60_000L
                FirebaseBridge.publicarExtra(Prefs.minutosExtraHoy)
                Bloqueo.ocultar()
                Dueno.barraDeEstado(this, false)
                revisar()
            }
            "reset_extra" -> {
                Prefs.minutosExtraHoy = 0
                Prefs.prorrogaHasta = 0L
                FirebaseBridge.publicarExtra(0)
                revisar()
            }
            "refresh_apps" -> publicarApps()
            "refresh_usage" -> publicarUso()
            "screen_off" -> AdminReceiver.apagarPantalla(this)
        }
    }

    /** Si la niña enciende la pantalla estando bloqueada, la ventana vuelve al frente. */
    private val pantallaReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (Bloqueo.activo) {
                hilo.postDelayed({ Bloqueo.traerAlFrente(this@GuardianService) }, 300)
            }
        }
    }

    // ---------- Aviso permanente ----------

    private fun crearCanal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val canal = NotificationChannel(
                CANAL, getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_LOW
            )
            canal.description = getString(R.string.notif_channel_desc)
            canal.setShowBadge(false)
            nm.createNotificationChannel(canal)
        }
    }

    /**
     * Lo que Anto ve al bajar las notificaciones. La idea es que siempre
     * sepa cuanto le queda, sin tener que preguntar.
     */
    private fun textoCuentaAtras(v: Veredicto): String {
        if (Bloqueo.activo) return "Tablet bloqueada"
        if (reglas.pausado) return "Modo libre: sin limites ahora mismo"
        val m = v.minutosRestantes
        if (m < 0) return "Tiempo libre de pantalla"
        if (m == 0) return "Se acabo el tiempo de hoy"
        if (m < 60) return "Te quedan " + m + " minutos"
        val h = m / 60
        val r = m % 60
        return if (r == 0) "Te quedan " + h + " horas"
        else "Te quedan " + h + " h " + r + " min"
    }

    private fun ponerEnPrimerPlano(texto: String) {
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        val n: Notification = androidx.core.app.NotificationCompat.Builder(this, CANAL)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(texto)
            .setSmallIcon(R.drawable.ic_notif)
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
            .setContentIntent(abrir)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(ID_NOTIF, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID_NOTIF, n)
        }
    }

    companion object {
        private const val CANAL = "guardian_activo"
        private const val ID_NOTIF = 4411
        private const val INTERVALO_MS = 30_000L

        fun arrancar(ctx: Context) {
            val i = Intent(ctx, GuardianService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startForegroundService(i)
                } else {
                    ctx.startService(i)
                }
            } catch (e: Exception) {
                // En algunos estados Android no deja arrancar desde segundo plano:
                // la alarma de respaldo lo intentara de nuevo
            }
        }

        fun parar(ctx: Context) {
            Prefs.protegido = false
            AlarmReceiver.cancelar(ctx)
            ctx.stopService(Intent(ctx, GuardianService::class.java))
        }
    }
}
