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
        if (esPantallaPeligrosa(pkg, ev)) {
            salirDeAqui("Esta parte esta protegida")
            FirebaseBridge.avisarIntentoDesactivar()
            return
        }

        // 3. Aplicar la lista de apps permitidas y los limites por app
        if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            comprobarApp(pkg)
        }
    }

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
        return PALABRAS_CLAVE.any { todo.contains(it) }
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
        // Si desactivan la accesibilidad, que quede constancia
        if (Prefs.protegido) FirebaseBridge.avisarIntentoDesactivar()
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

        /** Si alguna de estas aparece en pantalla, damos marcha atras. */
        private val PALABRAS_CLAVE = listOf(
            "guardian",
            "administrador de dispositivo",
            "administradores de dispositivo",
            "device admin",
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
