package com.hogar.guardian

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * El vigilante.
 *
 * Android le cuenta a este servicio que aplicacion acaba de abrirse. Con eso:
 *  - cierra las apps que no estan permitidas,
 *  - vuelve a poner la pantalla de bloqueo delante si la han tapado,
 *  - e impide llegar a las pantallas de Ajustes desde las que se podria
 *    desactivar o desinstalar el Guardian.
 */
class WatchService : AccessibilityService() {

    private val hilo = Handler(Looper.getMainLooper())
    private var ultimoAviso = 0L
    private var ultimoPaqueteAvisado = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        Prefs.init(this)
        // Si hemos vuelto, no hubo sabotaje: era una actualizacion
        Prefs.accesibilidadCaidaEn = 0L
        if (Prefs.protegido) GuardianService.arrancar(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        val pkg = ev.packageName?.toString() ?: return
        if (pkg == packageName) return

        if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            appEnPantalla = pkg
        }

        // 1. Si esta bloqueada, nada puede quedar por delante
        if (Bloqueo.activo) {
            hilo.post { Bloqueo.traerAlFrente(this) }
            return
        }

        if (!Prefs.protegido) return

        // 2. Proteger el propio Guardian de que lo desactiven o desinstalen
        if (esPantallaPeligrosa(pkg, ev) || esPantallaDelicada(pkg, ev)) {
            salirDeAqui("Esta parte esta protegida")
            // Un aviso cada dos minutos como mucho: navegando por Ajustes
            // se disparaba una y otra vez, y diez alertas iguales no dicen
            // mas que una, solo hacen que dejes de mirarlas.
            val ahora = System.currentTimeMillis()
            if (ahora - ultimoAvisoSabotaje > 120_000L) {
                ultimoAvisoSabotaje = ahora
                FirebaseBridge.avisarIntentoDesactivar()
            }
            return
        }

        // 3. Aplicar la lista de apps permitidas y los limites por app
        if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            comprobarApp(pkg)
        }
    }

    private var ultimoAvisoSabotaje = 0L

    private fun comprobarApp(pkg: String) {
        if (pkg in SIEMPRE_PERMITIDAS) return
        val reglas = Reglas.desdeJson(Prefs.reglasJson)
        val usados = if (reglas.limitesPorApp.containsKey(pkg)) {
            UsoApps.minutosDeApp(this, pkg)
        } else 0

        val (permitida, motivo) = MotorReglas.appPermitida(reglas, pkg, usados)
        if (!permitida) {
            val nombre = UsoApps.nombreDeApp(this, pkg)
            salirDeAqui(motivo)
            val ahora = System.currentTimeMillis()
            if (pkg != ultimoPaqueteAvisado || ahora - ultimoAviso > 60_000L) {
                ultimoAviso = ahora
                ultimoPaqueteAvisado = pkg
                FirebaseBridge.avisarAppBloqueada(nombre)
            }
        }
    }

    /** Detecta las pantallas desde las que se podria desarmar el Guardian. */
    private fun esPantallaPeligrosa(pkg: String, ev: AccessibilityEvent): Boolean {
        if (pkg !in PKGS_SENSIBLES) return false

        // Solo molestamos si en pantalla se habla del Guardian o de sus permisos
        val textos = mutableListOf<String>()
        ev.text?.forEach { textos.add(it.toString().lowercase()) }
        ev.className?.let { textos.add(it.toString().lowercase()) }
        recogerTextos(rootInActiveWindow, textos, 0)

        val todo = textos.joinToString(" ")
        val nombraAlGuardian = PALABRAS_GRAVES.any { todo.contains(it) }
        if (nombraAlGuardian) return true
        // Una palabra suelta de las leves no basta: haria saltar la alarma
        // por abrir Ajustes a cualquier cosa.
        return false
    }

    /**
     * Las palabras leves sirven para dar marcha atras, pero NO para avisarte:
     * asi no te llegan alertas por cada vez que entra en Ajustes.
     */
    private fun esPantallaDelicada(pkg: String, ev: AccessibilityEvent): Boolean {
        if (pkg !in PKGS_SENSIBLES) return false
        val textos = mutableListOf<String>()
        ev.text?.forEach { textos.add(it.toString().lowercase()) }
        recogerTextos(rootInActiveWindow, textos, 0)
        val todo = textos.joinToString(" ")
        return PALABRAS_LEVES.any { todo.contains(it) } &&
            PALABRAS_GRAVES.any { todo.contains(it) }
    }

    private fun recogerTextos(nodo: AccessibilityNodeInfo?, destino: MutableList<String>, nivel: Int) {
        if (nodo == null || nivel > 6 || destino.size > 120) return
        nodo.text?.let { destino.add(it.toString().lowercase()) }
        nodo.contentDescription?.let { destino.add(it.toString().lowercase()) }
        for (i in 0 until nodo.childCount) {
            recogerTextos(nodo.getChild(i), destino, nivel + 1)
        }
    }

    private fun salirDeAqui(motivo: String) {
        hilo.post {
            performGlobalAction(GLOBAL_ACTION_BACK)
            hilo.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 180)
            if (motivo.isNotBlank()) {
                try {
                    Toast.makeText(this, motivo, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) { }
            }
        }
    }

    override fun onInterrupt() { }

    override fun onUnbind(intent: Intent?): Boolean {
        /*
         * Que nos desvinculen puede significar dos cosas muy distintas:
         * que hayan apagado la accesibilidad a mano, o que se este
         * actualizando la app. Lo segundo pasa cada vez que instalas una
         * version nueva, y avisar ahi llenaba el panel de alarmas falsas.
         *
         * Asi que solo dejamos la hora anotada. Si en un minuto el servicio
         * no ha vuelto, GuardianService da la alarma; si ha vuelto, no hubo
         * tal sabotaje y la marca se borra.
         */
        if (Prefs.protegido) Prefs.accesibilidadCaidaEn = System.currentTimeMillis()
        return super.onUnbind(intent)
    }

    companion object {
        /** Ultima app que se ha abierto; el panel la muestra en tiempo real. */
        @Volatile
        var appEnPantalla: String = ""

        private val PKGS_SENSIBLES = setOf(
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.miui.securitycenter",
            "com.samsung.android.lool",
            "com.coloros.safecenter",
            "com.huawei.systemmanager"
        )

        /**
         * Estas bastan por si solas: o nombran al Guardian, o son la pantalla
         * de administradores de dispositivo, que ya es peligrosa de por si.
         */
        private val PALABRAS_GRAVES = listOf(
            "guardian",
            "guardián",
            "administrador de dispositivo",
            "administradores de dispositivo",
            "device admin"
        )

        /**
         * Estas, en cambio, solo cuentan si ademas se nombra al Guardian.
         *
         * Antes bastaban solas, y eso daba avisos falsos: "Accesibilidad"
         * aparece en el menu principal de Ajustes, asi que entrar a subir el
         * brillo saltaba la alarma y te echaba de la pantalla. Cuando el
         * peligro es de verdad (la lista de servicios de accesibilidad, la
         * ficha de la app) el nombre del Guardian esta siempre en pantalla.
         */
        private val PALABRAS_LEVES = listOf(
            "accesibilidad",
            "accessibility",
            "desinstalar",
            "uninstall",
            "forzar detencion",
            "forzar parada",
            "force stop",
            "mostrar sobre otras",
            "superponer",
            "appear on top",
            "acceso de uso",
            "acceso al uso",
            "usage access",
            "borrar datos",
            "clear data"
        )

        /** Nunca estorbamos al telefono, la camara ni al propio launcher. */
        private val SIEMPRE_PERMITIDAS = setOf(
            "com.android.systemui",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.emergency",
            "com.android.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher"
        )
    }
}
