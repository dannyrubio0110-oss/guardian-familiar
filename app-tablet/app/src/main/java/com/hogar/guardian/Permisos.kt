package com.hogar.guardian

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils

/** Comprueba y pide los permisos especiales que necesita el Guardian. */
object Permisos {

    fun puedeDibujarEncima(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun pedirDibujarEncima(ctx: Context) {
        ctx.startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + ctx.packageName)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun tieneAccesoAlUso(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val modo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        }
        return modo == AppOpsManager.MODE_ALLOWED
    }

    fun pedirAccesoAlUso(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun accesibilidadActiva(ctx: Context): Boolean {
        val esperado = ComponentName(ctx, WatchService::class.java).flattenToString()
        val activos = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val sp = TextUtils.SimpleStringSplitter(':')
        sp.setString(activos)
        while (sp.hasNext()) {
            val s = sp.next()
            if (s.equals(esperado, ignoreCase = true)) return true
            // Algunas marcas guardan el nombre corto de la clase
            if (s.endsWith("/.WatchService") && s.startsWith(ctx.packageName)) return true
        }
        return false
    }

    fun pedirAccesibilidad(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun esAdministrador(ctx: Context): Boolean {
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(ctx, AdminReceiver::class.java))
    }

    fun pedirAdministrador(ctx: Context) {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                ComponentName(ctx, AdminReceiver::class.java)
            )
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                ctx.getString(R.string.admin_description)
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    fun bateriaSinLimite(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    @android.annotation.SuppressLint("BatteryLife")
    fun pedirBateriaSinLimite(ctx: Context) {
        ctx.startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + ctx.packageName)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** True cuando ya esta todo lo imprescindible concedido. */
    fun todoListo(ctx: Context): Boolean =
        puedeDibujarEncima(ctx) && tieneAccesoAlUso(ctx) && accesibilidadActiva(ctx)
}
