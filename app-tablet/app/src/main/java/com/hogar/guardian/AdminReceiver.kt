package com.hogar.guardian

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Administrador de dispositivo. Nos da el poder de apagar la pantalla de verdad
 * y nos avisa si alguien intenta quitarnos ese permiso.
 */
class AdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "Guardian activado", Toast.LENGTH_SHORT).show()
    }

    /** Si intentan desactivarnos, avisamos en el panel y mostramos este texto. */
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        FirebaseBridge.avisarIntentoDesactivar()
        return "Si desactivas esto, los limites y horarios dejaran de funcionar. " +
            "Papa o mama recibiran un aviso."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        FirebaseBridge.avisarIntentoDesactivar()
    }

    companion object {
        fun componente(ctx: Context) = ComponentName(ctx, AdminReceiver::class.java)

        /** Apaga la pantalla. Respaldo por si la ventana de bloqueo fallara. */
        fun apagarPantalla(ctx: Context) {
            try {
                val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                if (dpm.isAdminActive(componente(ctx))) dpm.lockNow()
            } catch (e: Exception) {
                // sin permiso de administrador: nos quedamos con la ventana de bloqueo
            }
        }
    }
}
