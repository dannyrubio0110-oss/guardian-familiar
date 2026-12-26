package com.hogar.guardian

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.hogar.guardian.databinding.ActivityMainBinding

/**
 * La pantalla de configuracion de la tablet. La abres tu, con tu PIN,
 * para conceder permisos y vincularla con el panel. La niña no deberia entrar aqui.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private var desbloqueada = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.txtDeviceId.text = "Codigo de la tablet: " + Prefs.deviceId
        b.edtEmail.setText(Prefs.cuentaEmail)

        conectarBotones()

        if (Prefs.tienePin) pedirPin() else desbloqueada = true
    }

    override fun onResume() {
        super.onResume()
        refrescarEstado()
    }

    /** Si ya hay PIN, hay que escribirlo para ver y cambiar la configuracion. */
    private fun pedirPin() {
        val campo = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"
        }
        AlertDialog.Builder(this)
            .setTitle("Configuracion protegida")
            .setMessage("Escribe tu PIN para continuar")
            .setView(campo)
            .setCancelable(false)
            .setPositiveButton("Entrar") { _, _ ->
                if (Prefs.comprobarPin(campo.text.toString())) {
                    desbloqueada = true
                    refrescarEstado()
                } else {
                    Toast.makeText(this, "PIN incorrecto", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            .setNegativeButton("Salir") { _, _ -> finish() }
            .show()
    }

    private fun conectarBotones() {
        b.btnOverlay.setOnClickListener { Permisos.pedirDibujarEncima(this) }
        b.btnUsage.setOnClickListener { Permisos.pedirAccesoAlUso(this) }
        b.btnAccessibility.setOnClickListener {
            Toast.makeText(
                this,
                "Busca \"Guardian Familiar\" en la lista y activalo",
                Toast.LENGTH_LONG
            ).show()
            Permisos.pedirAccesibilidad(this)
        }
        b.btnAdmin.setOnClickListener { Permisos.pedirAdministrador(this) }
        b.btnBattery.setOnClickListener { Permisos.pedirBateriaSinLimite(this) }
        b.btnNotif.setOnClickListener { pedirNotificaciones() }

        b.btnSaveFirebase.setOnClickListener {
            val texto = b.edtFirebase.text.toString()
            if (texto.isBlank()) {
                Toast.makeText(this, "Pega la configuracion de Firebase", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (Prefs.guardarFirebaseDesdeTexto(texto)) {
                b.edtFirebase.setText("")
                FirebaseBridge.reiniciar(this)
                Toast.makeText(
                    this,
                    "Proyecto guardado: " + Prefs.fbProjectId,
                    Toast.LENGTH_LONG
                ).show()
                refrescarEstado()
            } else {
                Toast.makeText(
                    this,
                    "No encuentro apiKey, appId ni databaseURL en ese texto",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        b.btnSaveAccount.setOnClickListener {
            val email = b.edtEmail.text.toString().trim()
            val pass = b.edtPass.text.toString()
            if (email.isBlank() || pass.isBlank()) {
                Toast.makeText(this, "Escribe el correo y la contrasena", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!Prefs.tieneFirebase) {
                Toast.makeText(
                    this,
                    "Pega primero la configuracion de Firebase, aqui arriba",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            Prefs.cuentaEmail = email
            Prefs.cuentaPass = pass
            FirebaseBridge.init(this)
            FirebaseBridge.conectar {
                runOnUiThread {
                    Toast.makeText(this, "Vinculada correctamente", Toast.LENGTH_LONG).show()
                    refrescarEstado()
                }
            }
            Toast.makeText(this, "Conectando...", Toast.LENGTH_SHORT).show()
        }

        b.btnSavePin.setOnClickListener {
            val pin = b.edtPin.text.toString()
            if (pin.length < 4) {
                Toast.makeText(this, "El PIN debe tener al menos 4 digitos", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Prefs.guardarPin(pin)
            b.edtPin.setText("")
            Toast.makeText(this, "PIN guardado. No lo olvides.", Toast.LENGTH_LONG).show()
            refrescarEstado()
        }

        b.btnStart.setOnClickListener {
            if (!Permisos.todoListo(this)) {
                Toast.makeText(
                    this,
                    "Faltan permisos: revisa los pasos 1, 2 y 3",
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            if (!Prefs.tienePin) {
                Toast.makeText(this, "Pon primero un PIN", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (!Prefs.tieneFirebase) {
                Toast.makeText(this, "Falta la configuracion de Firebase", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (Prefs.cuentaEmail.isBlank()) {
                Toast.makeText(this, "Vincula primero la cuenta del panel", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (Prefs.protegido) {
                confirmarParada()
            } else {
                Prefs.protegido = true
                Dueno.blindar(this)
                GuardianService.arrancar(this)
                Toast.makeText(this, "Proteccion activada", Toast.LENGTH_SHORT).show()
                refrescarEstado()
            }
        }

        b.btnTestLock.setOnClickListener {
            if (!Permisos.puedeDibujarEncima(this)) {
                Toast.makeText(this, "Falta el permiso 1", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Bloqueo.mostrar(
                this,
                "Prueba de bloqueo",
                "Manten pulsada la esquina inferior derecha para poner el PIN"
            )
        }
    }

    private fun confirmarParada() {
        val esDueno = Dueno.activo(this)
        val d = AlertDialog.Builder(this)
            .setTitle("Desactivar la proteccion")
            .setMessage(
                if (esDueno)
                    "La tablet dejara de tener limites ni horarios.\n\n" +
                        "La app seguira siendo dueña del dispositivo, asi que podras " +
                        "volver a activarla cuando quieras. Para poder desinstalarla, " +
                        "usa \"Soltar la tablet\"."
                else
                    "La tablet dejara de tener limites ni horarios. Seguro?"
            )
            .setPositiveButton("Desactivar") { _, _ ->
                Dueno.desblindar(this)
                GuardianService.parar(this)
                Bloqueo.ocultar()
                Toast.makeText(this, "Proteccion desactivada", Toast.LENGTH_SHORT).show()
                refrescarEstado()
            }
            .setNegativeButton("Cancelar", null)

        if (esDueno) {
            d.setNeutralButton("Soltar la tablet") { _, _ -> confirmarRenuncia() }
        }
        d.show()
    }

    /**
     * Renunciar al modo fuerte no tiene vuelta atras sin formatear,
     * asi que se avisa bien claro antes.
     */
    private fun confirmarRenuncia() {
        AlertDialog.Builder(this)
            .setTitle("Soltar la tablet")
            .setMessage(
                "La app dejara de ser dueña del dispositivo y se podra desinstalar.\n\n" +
                    "Esto NO se puede deshacer: para volver al modo fuerte habria que " +
                    "formatear la tablet otra vez. Seguro?"
            )
            .setPositiveButton("Si, soltarla") { _, _ ->
                GuardianService.parar(this)
                Bloqueo.ocultar()
                val ok = Dueno.renunciar(this)
                Toast.makeText(
                    this,
                    if (ok) "Hecho. Ya se puede desinstalar." else "No se pudo soltar.",
                    Toast.LENGTH_LONG
                ).show()
                refrescarEstado()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun pedirNotificaciones() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101
                )
                return
            }
        }
        Toast.makeText(this, "Las notificaciones ya estan permitidas", Toast.LENGTH_SHORT).show()
    }

    /** Pinta en verde lo que ya esta hecho y en rojo lo que falta. */
    private fun refrescarEstado() {
        fun marcar(btn: Button, texto: String, hecho: Boolean) {
            btn.text = (if (hecho) "OK  " else "- ") + texto
            btn.setBackgroundColor(if (hecho) 0xFF166534.toInt() else 0xFF475569.toInt())
        }

        marcar(b.btnOverlay, "1. Mostrar sobre otras apps", Permisos.puedeDibujarEncima(this))
        marcar(b.btnUsage, "2. Acceso al uso de aplicaciones", Permisos.tieneAccesoAlUso(this))
        marcar(b.btnAccessibility, "3. Servicio de accesibilidad", Permisos.accesibilidadActiva(this))
        marcar(b.btnAdmin, "4. Administrador de dispositivo", Permisos.esAdministrador(this))
        marcar(b.btnBattery, "5. Quitar limite de bateria", Permisos.bateriaSinLimite(this))

        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
        marcar(b.btnNotif, "6. Permitir notificaciones", notifOk)

        marcar(b.btnSavePin, if (Prefs.tienePin) "PIN configurado" else "Guardar PIN", Prefs.tienePin)
        marcar(
            b.btnSaveFirebase,
            if (Prefs.tieneFirebase) "Proyecto: " + Prefs.fbProjectId else "Guardar configuracion",
            Prefs.tieneFirebase
        )
        marcar(
            b.btnSaveAccount,
            if (Prefs.cuentaEmail.isBlank()) "Vincular con el panel" else "Cuenta: " + Prefs.cuentaEmail,
            Prefs.cuentaEmail.isNotBlank()
        )

        val listo = Permisos.todoListo(this) && Prefs.tienePin &&
            Prefs.tieneFirebase && Prefs.cuentaEmail.isNotBlank()
        val modo = if (Dueno.activo(this)) "MODO FUERTE - " else ""
        if (Prefs.protegido) {
            b.txtStatus.text = modo + "Proteccion activa"
            b.txtStatus.setTextColor(0xFF4ADE80.toInt())
            b.txtStatusDetail.text = Dueno.resumen(this) + "\nCodigo: " + Prefs.deviceId
            b.btnStart.text = "DESACTIVAR PROTECCION"
            b.btnStart.setBackgroundColor(0xFFDC2626.toInt())
        } else {
            b.txtStatus.text = "Proteccion desactivada"
            b.txtStatus.setTextColor(0xFFF87171.toInt())
            b.txtStatusDetail.text =
                if (listo) "Todo listo. Pulsa ACTIVAR PROTECCION."
                else "Completa los pasos que siguen en gris."
            b.btnStart.text = "ACTIVAR PROTECCION"
            b.btnStart.setBackgroundColor(0xFF16A34A.toInt())
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refrescarEstado()
    }
}
