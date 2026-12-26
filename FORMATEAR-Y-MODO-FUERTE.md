# Formatear la tablet y dejarla en modo fuerte

Esta es la guía para tu caso: tablet bloqueada por PIN olvidado, que vas a
formatear y en la que quieres instalar el Guardián con control total.

**Ten a mano:** el correo de Google de la tablet y su contraseña. Sin eso no
pases del paso 2.

---

## Antes de empezar: lee esto

### El orden importa mucho

El "modo fuerte" (dueño del dispositivo) **solo se puede conceder si la tablet
no tiene ninguna cuenta de Google añadida**. Y al formatear, Android te va a
pedir precisamente esa cuenta para comprobar que la tablet es tuya.

La salida es ésta: pasas la comprobación, terminas de arrancar, **quitas la
cuenta** en Ajustes, y entonces concedemos el modo fuerte. Después la vuelves a
añadir.

### Puede que no salga, y no pasa nada

En algunas marcas y versiones de Android, aunque quites la cuenta, el sistema
sigue negándose a conceder el modo fuerte. Si pasa eso, la app se queda en modo
normal: hace exactamente lo mismo (bloqueos, horarios, límites, estadísticas),
solo que un adulto con conocimientos podría desactivarla desde Ajustes. Para una
niña pequeña es más que suficiente.

**No formatees la tablet por segunda vez intentando que salga.** No cambia nada.

---

## Paso 1 · Compilar la app (hazlo ya, mientras tanto)

Esto tarda y puede ir en paralelo al formateo, así que empieza por aquí.
Sigue **[DESDE-EL-MOVIL.md](DESDE-EL-MOVIL.md)**, pasos 1 a 3:

1. Subir el proyecto a GitHub.
2. Crear el proyecto de Firebase (guarda el bloque `firebaseConfig`).
3. Lanzar la compilación en **Actions**.

Cuando acabe tendrás el APK en la pestaña **Releases**. Descárgalo **al PC**
esta vez, no a la tablet: lo vas a instalar por cable.

Déjalo en una carpeta fácil, por ejemplo `Descargas\guardian-familiar.apk`.

---

## Paso 2 · Formatear la tablet

Como no puedes entrar, hay que hacerlo desde el modo *recovery*, con los botones
físicos.

1. Apaga la tablet del todo (mantén el botón de encendido, *Apagar*).
   Si no te deja, mantén **encendido + volumen abajo** unos 20 segundos hasta
   que se apague sola.
2. Con la tablet apagada, mantén pulsados a la vez **encendido + volumen
   arriba** hasta que aparezca un menú con letras pequeñas.
   - En algunas marcas es **encendido + volumen abajo**, o los tres botones.
     Si el primer intento no sale, prueba la otra combinación.
3. En ese menú **la pantalla táctil no funciona**: te mueves con los botones de
   volumen y seleccionas con el de encendido.
4. Busca **Wipe data / factory reset** → seleccionar → **Yes**.
5. Cuando termine: **Reboot system now**.

Tarda unos minutos. La tablet arrancará como recién sacada de la caja.

> Si en vez del menú te sale un muñeco de Android tumbado con "No command":
> mantén **encendido** y pulsa una vez **volumen arriba**. Aparecerá el menú.

---

## Paso 3 · El arranque, con cuidado

Aquí es donde se decide si el modo fuerte va a poder ser.

1. Idioma → siguiente.
2. **Conéctate al wifi** (hace falta para la comprobación antirrobo).
3. Android te pedirá **la cuenta de Google que tenía la tablet**. Pon tu correo
   y tu contraseña. Esta es la pantalla de la que te avisé.
4. A partir de ahí, **salta todo lo que puedas**: *Omitir*, *Ahora no*, *No,
   gracias*. No copies datos de otro dispositivo.
5. **No pongas PIN ni huella todavía.** Lo harás al final.
6. Termina el asistente hasta ver el escritorio.

### 3.1 Quitar la cuenta de Google

Este paso es el que permite el modo fuerte:

1. **Ajustes** → **Cuentas** (o *Usuarios y cuentas*, o *Contraseñas y cuentas*).
2. Toca tu cuenta de Google → **Quitar cuenta** → confirmar.
3. Comprueba que la lista queda vacía. Si hay cuentas de la marca (Samsung,
   Xiaomi…), quítalas también.

> Tranquilo: la comprobación antirrobo ya está pasada. Quitar la cuenta ahora no
> vuelve a bloquear la tablet.

### 3.2 Activar la depuración USB

1. **Ajustes** → **Acerca de la tablet** → busca **Número de compilación** y
   **tócalo siete veces seguidas**. Saldrá "Ya eres programador".
2. Vuelve atrás → **Sistema** → **Opciones de desarrollador**.
3. Activa **Depuración USB**.

---

## Paso 4 · Conectar al PC y dejarla lista

Conecta la tablet a este PC con el cable. En la tablet saldrá
**"¿Permitir depuración USB?"** → marca *Permitir siempre desde este equipo* →
**Permitir**.

Abre PowerShell y comprueba que la ve:

```powershell
cd $HOME\Desktop\ControlParental\scripts
powershell -ExecutionPolicy Bypass -File 0-comprobar.ps1
```

Debe decir **Tablet conectada y autorizada** con el modelo.

### 4.1 Instalar la app

Cambia la ruta si dejaste el APK en otro sitio:

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb install -r -g "$HOME\Downloads\guardian-familiar.apk"
```

Debe terminar con **Success**.

### 4.2 Conceder todo, incluido el modo fuerte

```powershell
powershell -ExecutionPolicy Bypass -File 2-permisos.ps1
```

Este script concede los permisos especiales y, al final, intenta el modo fuerte.
Fíjate en la última línea del resumen:

- `Modo fuerte: SI - control total` → perfecto, lo tienes.
- `Modo fuerte: no - modo normal` → no se pudo. Sigue adelante igual; la app
  funciona.

---

## Paso 5 · Volver a dejar la tablet usable

Ya puedes desconectar el cable.

1. **Ajustes** → **Cuentas** → **Añadir cuenta** → Google → entra con tu cuenta.
   (Hace falta para instalar apps de Play Store.)
2. Instala las apps que vaya a usar la niña.
3. Pon un **bloqueo de pantalla** nuevo (PIN o patrón) y **apúntalo esta vez**.
   Es el PIN de Android, distinto del PIN del Guardián.

---

## Paso 6 · Configurar el Guardián

Abre **Guardián Familiar** en la tablet:

1. **CONEXIÓN CON TU PROYECTO** → pega el bloque `firebaseConfig` que guardaste
   → *Guardar configuración*.
2. **TU CUENTA** → correo y contraseña de Firebase → *Vincular con el panel*.
3. **PIN** → el PIN del Guardián → *Guardar PIN*. **Apúntalo.**
4. Comprueba que los seis botones están verdes (el script ya debería haberlos
   puesto así).
5. **ACTIVAR PROTECCIÓN**.

Arriba debe poner **MODO FUERTE - Protección activa** si lo conseguiste.

Prueba el bloqueo. Para salir: toque largo en la **esquina inferior derecha** +
PIN.

---

## Paso 7 · Tu panel

Sigue el paso 7 de [DESDE-EL-MOVIL.md](DESDE-EL-MOVIL.md): publicar en GitHub
Pages, autorizar el dominio en Firebase y añadirlo a la pantalla de inicio del
móvil.

---

## Qué gana el modo fuerte

| | Modo normal | Modo fuerte |
|---|---|---|
| Bloquear desde el móvil | Sí | Sí |
| Horarios y límites | Sí | Sí |
| Estadísticas | Sí | Sí |
| Desinstalar la app | Se puede, con maña | **Imposible** |
| Formatear la tablet | Se puede | **Bloqueado** |
| Modo seguro (desactiva apps) | Se puede | **Bloqueado** |
| Cambiar la hora para burlar el horario | Se puede | **Bloqueado** |
| Apps prohibidas | Tapadas con una ventana | **Apagadas de verdad** |
| Crear otro usuario para saltárselo | Se puede | **Bloqueado** |

---

## Cómo deshacerlo el día de mañana

Con el modo fuerte, la app **no se puede quitar desde el PC**: Android no lo
permite, a propósito. Se hace desde la propia tablet:

**Guardián Familiar** → tu PIN → **DESACTIVAR PROTECCIÓN** → botón
**Soltar la tablet** → confirmar.

A partir de ahí se desinstala como cualquier app, o con `scripts\3-quitar.ps1`.

> Si pierdes el PIN del Guardián, la única salida vuelve a ser formatear. Esta
> vez apúntalo en algún sitio de verdad.

---

## Si algo se tuerce

| Qué pasa | Qué hacer |
|---|---|
| El recovery no aparece | Prueba la otra combinación de botones; busca "recovery" y el modelo exacto de tu tablet |
| Se quedó pidiendo la cuenta de Google y no la acepta | Espera 24 h y reinténtalo: Google a veces tarda en reconocer el cambio |
| `adb devices` la ve como *unauthorized* | Desbloquea la pantalla y acepta el aviso de depuración USB |
| `set-device-owner` dice que hay cuentas | Quedó alguna cuenta. Ajustes → Cuentas → quitarlas todas → reintenta el script |
| `set-device-owner` dice "already provisioned" | No se puede en esta versión de Android. Sigue en modo normal |
| Instalé el APK y luego formateé | Hay que volver a instalarlo; el formateo borra todo |
