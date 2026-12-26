package com.hogar.guardian

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager
import android.util.Log

/**
 * El "modo fuerte".
 *
 * Cuando la app se instala como dueña del dispositivo (device owner), Android le
 * da poderes que no tiene ninguna app normal: impedir que la desinstalen, impedir
 * que formateen la tablet, y apagar aplicaciones de verdad en lugar de taparlas
 * con una ventana encima.
 *
 * Solo se puede conceder con la tablet recien formateada y por cable:
 *     adb shell dpm set-device-owner com.hogar.guardian/.AdminReceiver
 *
 * Todo lo de aqui es opcional: si no se concedio, la app funciona igual pero
 * con la proteccion normal.
 */
object Dueno {

    private const val TAG = "GuardianBridge"

    private fun dpm(ctx: Context): DevicePolicyManager =
        ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    private fun admin(ctx: Context) = ComponentName(ctx, AdminReceiver::class.java)

    /** True si Android nos reconoce como dueños de la tablet. */
    fun activo(ctx: Context): Boolean =
        try { dpm(ctx).isDeviceOwnerApp(ctx.packageName) } catch (e: Exception) { false }

    // ---------- Blindaje ----------

    /**
     * Cierra las puertas por las que se podria quitar el Guardian.
     * Se llama al activar la proteccion.
     */
    fun blindar(ctx: Context) {
        if (!activo(ctx)) return
        val p = dpm(ctx)
        val a = admin(ctx)

        // Que no se pueda desinstalar la app
        intentar("bloquear desinstalacion") { p.setUninstallBlocked(a, ctx.packageName, true) }

        // Que no se pueda borrar la tablet para quitarsela de encima
        restringir(ctx, UserManager.DISALLOW_FACTORY_RESET)

        // Que no se pueda arrancar en modo seguro, que desactiva las apps de terceros
        restringir(ctx, UserManager.DISALLOW_SAFE_BOOT)

        // Que no se creen usuarios nuevos para saltarse los limites
        restringir(ctx, UserManager.DISALLOW_ADD_USER)

        // Que no se pueda cambiar la hora a mano para burlar el horario de dormir
        restringir(ctx, UserManager.DISALLOW_CONFIG_DATE_TIME)

        // Que no se puedan instalar apps de fuera de la tienda
        restringir(ctx, UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)

        // Que no se puedan desinstalar apps (ni la nuestra por otra via)
        restringir(ctx, UserManager.DISALLOW_UNINSTALL_APPS)

        // Conceder solos los permisos normales que la app necesita
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intentar("permitir notificaciones") {
                p.setPermissionGrantState(
                    a, ctx.packageName,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                    DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
                )
            }
        }
    }

    /** Vuelve a abrir todo. Se llama al desactivar la proteccion. */
    fun desblindar(ctx: Context) {
        if (!activo(ctx)) return
        val p = dpm(ctx)
        val a = admin(ctx)

        intentar("permitir desinstalacion") { p.setUninstallBlocked(a, ctx.packageName, false) }
        liberar(ctx, UserManager.DISALLOW_FACTORY_RESET)
        liberar(ctx, UserManager.DISALLOW_SAFE_BOOT)
        liberar(ctx, UserManager.DISALLOW_ADD_USER)
        liberar(ctx, UserManager.DISALLOW_CONFIG_DATE_TIME)

        // Despertamos cualquier app que hubiesemos dejado dormida
        try { suspender(ctx, emptyList()) } catch (e: Exception) { }
    }

    // ---------- Apagar aplicaciones de verdad ----------

    private var suspendidasAhora = emptySet<String>()

    /**
     * Deja dormidas las apps de la lista y despierta las demas.
     *
     * Una app suspendida no se abre: Android muestra un aviso suyo diciendo que
     * esta en pausa. Es mas limpio que taparla con una ventana, y no se puede
     * esquivar. Nunca tocamos la nuestra ni el propio sistema.
     */
    fun suspender(ctx: Context, paquetes: List<String>) {
        if (!activo(ctx)) return
        val p = dpm(ctx)
        val a = admin(ctx)

        val objetivo = paquetes
            .filter { it.isNotBlank() && it != ctx.packageName && !esIntocable(ctx, it) }
            .toSet()
        if (objetivo == suspendidasAhora) return

        val despertar = (suspendidasAhora - objetivo).toTypedArray()
        val dormir = (objetivo - suspendidasAhora).toTypedArray()

        if (despertar.isNotEmpty()) {
            intentar("despertar apps") { p.setPackagesSuspended(a, despertar, false) }
        }
        if (dormir.isNotEmpty()) {
            intentar("dormir apps") { p.setPackagesSuspended(a, dormir, true) }
        }
        suspendidasAhora = objetivo
    }

    /** El teclado, el marcador y el lanzador no se tocan: dejarian la tablet inservible. */
    private fun esIntocable(ctx: Context, pkg: String): Boolean {
        if (pkg.startsWith("com.android.systemui")) return true
        if (pkg.contains("inputmethod") || pkg.contains("latin")) return true
        if (pkg.contains("dialer") || pkg.contains("emergency")) return true
        if (pkg.contains("launcher") || pkg.contains("home")) return true
        if (pkg == "com.android.settings") return true
        return false
    }

    // ---------- Durante el bloqueo ----------

    /** Esconde la barra de estado mientras la tablet esta bloqueada. */
    fun barraDeEstado(ctx: Context, oculta: Boolean) {
        if (!activo(ctx)) return
        intentar("barra de estado") { dpm(ctx).setStatusBarDisabled(admin(ctx), oculta) }
    }

    // ---------- Utilidades ----------

    private fun restringir(ctx: Context, clave: String) =
        intentar("restringir " + clave) { dpm(ctx).addUserRestriction(admin(ctx), clave) }

    private fun liberar(ctx: Context, clave: String) =
        intentar("liberar " + clave) { dpm(ctx).clearUserRestriction(admin(ctx), clave) }

    /**
     * Cada politica se aplica por separado y los fallos no se propagan: hay
     * fabricantes que no admiten alguna, y eso no debe tumbar a las demas.
     */
    private fun intentar(que: String, accion: () -> Unit) {
        try {
            accion()
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo " + que + ": " + e.message)
        }
    }

    /**
     * Renuncia a ser dueño de la tablet.
     *
     * Es la unica forma de deshacerlo: ni siquiera por cable se puede quitar un
     * device owner desde fuera. Sin esto, la app seria imposible de desinstalar.
     * Se llama al desactivar la proteccion desde la pantalla de configuracion.
     */
    fun renunciar(ctx: Context): Boolean {
        if (!activo(ctx)) return true
        desblindar(ctx)
        return try {
            @Suppress("DEPRECATION")
            dpm(ctx).clearDeviceOwnerApp(ctx.packageName)
            true
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo renunciar al modo fuerte", e)
            false
        }
    }

    /** Texto para la pantalla de configuracion. */
    /**
     * Prohibe o permite instalar aplicaciones.
     *
     * Son dos cosas distintas y hacen falta las dos: la restriccion del sistema
     * impide instalar, y suspender Play Store impide que Anto se quede dando
     * vueltas en la tienda viendo cosas que no va a poder instalar.
     */
    fun instalarApps(ctx: Context, permitido: Boolean) {
        if (!activo(ctx)) return
        val p = dpm(ctx)
        val a = admin(ctx)

        if (permitido) {
            intentar("permitir instalar") { p.clearUserRestriction(a, UserManager.DISALLOW_INSTALL_APPS) }
        } else {
            intentar("prohibir instalar") { p.addUserRestriction(a, UserManager.DISALLOW_INSTALL_APPS) }
        }

        // Play Store y el instalador. Puede que el sistema se niegue a
        // suspenderlos; por eso WatchService los cierra tambien al vuelo.
        val tiendas = MotorReglas.TIENDAS.toTypedArray()
        intentar("tienda") {
            val fallidos = p.setPackagesSuspended(a, tiendas, !permitido)
            if (fallidos.isNotEmpty()) {
                Log.w(TAG, "No se pudieron suspender: " + fallidos.joinToString())
            }
        }
    }

    fun resumen(ctx: Context): String =
        if (activo(ctx)) "Modo fuerte: la app no se puede desinstalar ni desactivar"
        else "Modo normal: protegida, pero un adulto con maña podria quitarla"

}
