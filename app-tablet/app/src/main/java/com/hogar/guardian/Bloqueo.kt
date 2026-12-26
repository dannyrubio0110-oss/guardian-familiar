package com.hogar.guardian

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.animation.AnimationUtils
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * La pantalla de bloqueo.
 *
 * Es una ventana superpuesta al sistema, no una app normal: por eso no se quita
 * con el boton de inicio ni cambiando de aplicacion. Solo desaparece con tu PIN
 * o cuando tu la levantas desde el panel.
 */
object Bloqueo {

    private var vista: View? = null
    private var wm: WindowManager? = null
    private val hilo = Handler(Looper.getMainLooper())
    private var relojTarea: Runnable? = null

    @Volatile var activo: Boolean = false
        private set

    var motivoActual: String = ""
        private set

    /** Minutos que quedaran cuando se levante el bloqueo; -1 si no aplica. */
    private var textoExtra: String = ""

    /** Recado que le dejas escrito a Anto en la pantalla de bloqueo. */
    @Volatile var recado: String = ""

    /**
     * Codigo escondido dentro del recado. Si lo pones, aparece un boton
     * "Ya lo lei" y hay que teclearlo para seguir: obliga a leer el texto.
     * Son numeros porque sobre esta ventana el teclado del sistema no se
     * puede mostrar, y el numerico ya es nuestro.
     */
    @Volatile var palabraClave: String = ""

    @SuppressLint("InflateParams")
    fun mostrar(ctx: Context, motivo: String, extra: String = "") {
        hilo.post {
            motivoActual = motivo
            textoExtra = extra
            Prefs.bloqueado = true
            Prefs.motivoBloqueo = motivo

            if (vista != null) {
                actualizarTextos()
                traerAlFrente(ctx)
                return@post
            }
            if (!Permisos.puedeDibujarEncima(ctx)) return@post

            val v = LayoutInflater.from(ctx).inflate(R.layout.activity_lock, null)
            val manager = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_SYSTEM_ERROR
            }

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                tipo,
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE
            )
            lp.gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }

            prepararInteraccion(ctx, v)

            try {
                manager.addView(v, lp)
                vista = v
                wm = manager
                activo = true
                ocultarBarras(v)
                actualizarTextos()
                animar(ctx, v.findViewById(R.id.lockCuerpo))
                arrancarReloj()
            } catch (e: Exception) {
                // Si falla (permiso revocado), al menos apagamos la pantalla
                AdminReceiver.apagarPantalla(ctx)
            }
        }
    }

    fun ocultar() {
        hilo.post {
            relojTarea?.let { hilo.removeCallbacks(it) }
            relojTarea = null
            val v = vista
            if (v != null) {
                try {
                    wm?.removeView(v)
                } catch (e: Exception) {
                    // ya no estaba
                }
            }
            vista = null
            activo = false
            motivoActual = ""
            Prefs.bloqueado = false
            Prefs.motivoBloqueo = ""
        }
    }

    /** Vuelve a poner la ventana encima si algo la ha tapado. */
    fun traerAlFrente(ctx: Context) {
        val v = vista ?: return
        try {
            val lp = v.layoutParams as WindowManager.LayoutParams
            wm?.removeView(v)
            wm?.addView(v, lp)
            ocultarBarras(v)
        } catch (e: Exception) {
            // Si no se puede reubicar, la reconstruimos entera
            vista = null
            activo = false
            mostrar(ctx, motivoActual, textoExtra)
        }
    }

    private fun prepararInteraccion(ctx: Context, v: View) {
        val panelPin = v.findViewById<LinearLayout>(R.id.pinPanel)
        val esquina = v.findViewById<View>(R.id.secretCorner)
        val puntos = v.findViewById<TextView>(R.id.txtPinDots)
        val txtError = v.findViewById<TextView>(R.id.txtPinError)
        val btnCancel = v.findViewById<Button>(R.id.btnCancelPin)

        val btnLeido = v.findViewById<Button>(R.id.btnLeido)
        val titulo = v.findViewById<TextView>(R.id.txtPinTitulo)

        val tecleado = StringBuilder()
        var fallos = 0
        // false = esta pidiendo tu PIN; true = esta pidiendo el codigo del recado
        var modoRecado = false

        fun pintar() {
            puntos.text = "● ".repeat(tecleado.length).trim()
        }

        fun limpiar() {
            tecleado.setLength(0)
            pintar()
        }

        // El PIN solo aparece tras un toque largo en la esquina: la niña no lo ve
        esquina.setOnLongClickListener {
            modoRecado = false
            titulo?.text = "PIN"
            panelPin.visibility = View.VISIBLE
            animar(ctx, panelPin)
            limpiar()
            txtError.text = ""
            true
        }

        // "Ya lo lei": pide el codigo que va escondido en el recado
        btnLeido?.setOnClickListener {
            modoRecado = true
            titulo?.text = "Escribe el codigo del mensaje"
            panelPin.visibility = View.VISIBLE
            animar(ctx, panelPin)
            limpiar()
            txtError.text = ""
        }

        btnCancel.setOnClickListener {
            panelPin.visibility = View.GONE
            limpiar()
        }

        val digitos = listOf(
            R.id.key_0 to "0", R.id.key_1 to "1", R.id.key_2 to "2",
            R.id.key_3 to "3", R.id.key_4 to "4", R.id.key_5 to "5",
            R.id.key_6 to "6", R.id.key_7 to "7", R.id.key_8 to "8",
            R.id.key_9 to "9"
        )
        digitos.forEach { (id, d) ->
            v.findViewById<Button>(id).setOnClickListener {
                if (tecleado.length < 8) {
                    tecleado.append(d)
                    txtError.text = ""
                    pintar()
                }
            }
        }

        v.findViewById<Button>(R.id.key_del).setOnClickListener { limpiar() }

        v.findViewById<Button>(R.id.key_ok).setOnClickListener {
            val pin = tecleado.toString()
            val acierta =
                if (modoRecado) palabraClave.isNotBlank() && pin == palabraClave.trim()
                else Prefs.comprobarPin(pin)

            if (acierta) {
                fallos = 0
                limpiar()
                if (modoRecado) {
                    // Ya ha leido el recado: se retira para que no vuelva a salir
                    recado = ""
                    palabraClave = ""
                    FirebaseBridge.avisarRecadoLeido()
                }
                // Un desbloqueo a mano en la tablet levanta tambien el bloqueo manual
                FirebaseBridge.avisarDesbloqueoLocal()
                ocultar()
            } else {
                fallos++
                limpiar()
                txtError.text = when {
                    modoRecado && fallos >= 2 -> "No es ese. Lee el mensaje otra vez."
                    modoRecado -> "Ese codigo no es"
                    fallos >= 3 -> "PIN incorrecto. Pideselo a papa o mama."
                    else -> "PIN incorrecto"
                }
                if (fallos >= 5) {
                    panelPin.visibility = View.GONE
                    fallos = 0
                    if (!modoRecado) FirebaseBridge.avisarIntentoFallido()
                }
            }
        }

        // El boton Atras no debe cerrar nada
        v.isFocusableInTouchMode = true
        v.setOnKeyListener { _, codigo, evento ->
            if (evento.action == KeyEvent.ACTION_DOWN) {
                when (codigo) {
                    KeyEvent.KEYCODE_BACK -> {
                        if (panelPin.visibility == View.VISIBLE) {
                            panelPin.visibility = View.GONE
                            limpiar()
                        }
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_HOME,
                    KeyEvent.KEYCODE_APP_SWITCH -> return@setOnKeyListener true
                }
            }
            false
        }
    }

    /** Aparicion suave. Si algo falla, simplemente no hay animacion. */
    private fun animar(ctx: Context, v: View?) {
        if (v == null) return
        try {
            v.startAnimation(AnimationUtils.loadAnimation(ctx, R.anim.entrada_suave))
        } catch (e: Exception) {
        }
    }

    private fun ocultarBarras(v: View) {
        @Suppress("DEPRECATION")
        v.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            )
    }

    private fun actualizarTextos() {
        val v = vista ?: return
        v.findViewById<TextView>(R.id.txtLockReason)?.text = motivoActual
        v.findViewById<TextView>(R.id.txtClock)?.text = Hoy.hora()
        v.findViewById<TextView>(R.id.txtCountdown)?.text = textoExtra

        val caja = v.findViewById<View>(R.id.cajaRecado)
        val texto = v.findViewById<TextView>(R.id.txtRecado)
        val boton = v.findViewById<Button>(R.id.btnLeido)
        if (recado.isBlank()) {
            caja?.visibility = View.GONE
            boton?.visibility = View.GONE
        } else {
            caja?.visibility = View.VISIBLE
            texto?.text = recado
            boton?.visibility = if (palabraClave.isBlank()) View.GONE else View.VISIBLE
        }
    }

    private fun arrancarReloj() {
        relojTarea?.let { hilo.removeCallbacks(it) }
        val t = object : Runnable {
            override fun run() {
                actualizarTextos()
                hilo.postDelayed(this, 20_000L)
            }
        }
        relojTarea = t
        hilo.postDelayed(t, 20_000L)
    }
}
