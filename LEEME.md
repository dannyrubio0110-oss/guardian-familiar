# Guardián Familiar

Control parental completo para la tablet de tu hija, manejado desde tu teléfono
desde cualquier lugar.

Está todo escrito y listo. Lo que queda es: crear el proyecto de Firebase (gratis),
compilar la app y enchufar la tablet por USB. Calcula **una hora la primera vez**.

> ### ¿Sin PC a mano?
> **Lee [DESDE-EL-MOVIL.md](DESDE-EL-MOVIL.md)**: la app se compila gratis en los
> servidores de GitHub y los permisos se dan a mano en la tablet. No hace falta
> ni Android Studio, ni cable, ni ordenador.
> Este documento es la vía con PC, que es más rápida si lo tienes delante.

---

## Qué hace

**Desde tu teléfono, estés donde estés:**

- Bloquear la tablet al instante, y desbloquearla igual de rápido.
- Regalar tiempo extra (+15 min, +30 min, +1 hora) como premio.
- Poner un límite de minutos al día, distinto para cada día de la semana.
- Hora de dormir: se bloquea sola a las 20:30 y se desbloquea a las 07:00 (o lo que tú pongas).
- Bloquear aplicaciones sueltas, o al revés: que **solo** pueda abrir las que tú marques.
- Límite de minutos por aplicación concreta.
- Ver qué app tiene abierta ahora mismo, la batería y si está conectada.
- Estadísticas: tiempo por aplicación hoy y total de los últimos 7 días.
- Avisos cuando intenta abrir algo prohibido o tocar los Ajustes del Guardián.
- Pausar todos los límites de golpe (vacaciones, un viaje...).

**En la tablet:**

- Pantalla de bloqueo que no se quita con el botón de inicio, ni cambiando de app,
  ni apagando y encendiendo. Solo con tu PIN o desde tu panel.
- Teclado numérico propio y escondido: hay que mantener pulsada la esquina inferior
  derecha para que aparezca.
- Sigue funcionando sin internet, con las últimas reglas que guardó.
- Se reactiva sola al reiniciar la tablet.
- Bloquea el paso a las pantallas de Ajustes desde las que se podría desactivar.

---

## Qué necesitas en el PC de casa

**Android Studio** — https://developer.android.com/studio

Es lo único. Trae dentro el Java, el SDK de Android y el ADB. Instálalo con las
opciones por defecto y deja que descargue lo que pida la primera vez.

> En el PC donde se preparó este proyecto no había permisos de administrador y por
> eso no se pudo compilar allí. En casa, con Android Studio instalado, va directo.

---

## Paso 0 · Comprobar el equipo

Antes de nada, en el PC de casa:

```powershell
cd ControlParental\scripts
powershell -ExecutionPolicy Bypass -File 0-comprobar.ps1
```

No instala ni cambia nada: solo mira qué hay y te dice en rojo lo que falta.
Puedes volver a ejecutarlo tantas veces como quieras para ver cómo vas.

---

## Paso 1 · Crear el proyecto de Firebase

Firebase es el servicio de Google que hace de puente entre la tablet y tu teléfono.
Para un uso como este es **gratis de sobra** (el plan Spark no cuesta nada).

1. Entra en https://console.firebase.google.com y pulsa **Crear un proyecto**.
2. Nombre: `guardian-familiar` (o el que quieras). Puedes desactivar Google Analytics.
3. Espera a que termine y entra en el proyecto.

### 1.1 · Base de datos

1. Menú izquierdo → **Compilación** → **Realtime Database** → **Crear base de datos**.
2. Ubicación: la que te ofrezca (por ejemplo, Bélgica o EE. UU.).
3. Elige **Iniciar en modo bloqueado**. Las reglas buenas las pondremos luego.
4. Copia la URL que aparece arriba, del estilo
   `https://guardian-familiar-default-rtdb.europe-west1.firebasedatabase.app`.
   **La necesitarás en el paso 2.2.**

> Ojo: debe ser **Realtime Database**, no Firestore. Son dos productos distintos.

### 1.2 · Tu cuenta de acceso

1. Menú izquierdo → **Compilación** → **Authentication** → **Comenzar**.
2. Pestaña **Sign-in method** → **Correo electrónico/contraseña** → actívalo → Guardar.
3. Pestaña **Users** → **Agregar usuario**.
4. Pon un correo y una contraseña. **Esta es la cuenta que usarás en los dos sitios:**
   en el panel de tu teléfono y en la app de la tablet.
   No hace falta que el correo exista de verdad, pero apúntalo bien.

### 1.3 · Copiar los datos de conexión

1. Rueda dentada (arriba a la izquierda) → **Configuración del proyecto**.
2. Abajo, en "Tus apps", pulsa el icono **Web** (`</>`).
3. Apodo: `panel` → **Registrar app**.
4. Te enseñará un bloque de código así:

   ```js
   const firebaseConfig = {
     apiKey: "AIzaSy...",
     authDomain: "guardian-familiar.firebaseapp.com",
     projectId: "guardian-familiar",
     storageBucket: "guardian-familiar.appspot.com",
     messagingSenderId: "123456789012",
     appId: "1:123456789012:web:abc123"
   };
   ```

5. **Cópialo entero y guárdalo a mano** (mándatelo por WhatsApp a ti mismo, por
   ejemplo). Lo pegarás dos veces: una en la tablet y otra en el panel.

> **No hace falta `google-services.json`.** La app pide estos datos en su pantalla
> de configuración y los guarda en la tablet. Así el APK no lleva dentro nada tuyo
> y se puede compilar en cualquier sitio, incluso en la nube.

> Si en el bloque no aparece `databaseURL`, da igual: tanto la app como el panel la
> deducen del `projectId`.

### 1.5 · Reglas de seguridad

En **Realtime Database** → pestaña **Reglas**, borra lo que haya y pega esto:

```json
{
  "rules": {
    "u": {
      "$uid": {
        ".read": "$uid === auth.uid",
        ".write": "$uid === auth.uid"
      }
    }
  }
}
```

Pulsa **Publicar**. Con esto, solo tu cuenta puede leer y escribir tus datos:
nadie más, aunque conozca el código de la tablet.

---

## Paso 2 · Compilar e instalar en la tablet

1. Abre **Android Studio** → *Open* → elige la carpeta `ControlParental\app-tablet`.
2. Espera a que termine de sincronizar (abajo verás la barra de progreso).
   La primera vez descarga bastantes cosas; es normal que tarde.
3. Conecta la tablet por USB. Acepta en la tablet el aviso **"¿Permitir depuración USB?"**
   y marca "Permitir siempre desde este equipo".
4. En Android Studio, elige la tablet arriba y pulsa el botón **Run** (el triángulo verde).

**O bien, desde PowerShell** (una vez que Studio haya sincronizado al menos una vez):

```powershell
cd ControlParental\scripts
powershell -ExecutionPolicy Bypass -File 1-instalar.ps1
```

---

## Paso 3 · Dar los permisos por USB

Con la tablet aún conectada:

```powershell
powershell -ExecutionPolicy Bypass -File 2-permisos.ps1
```

Este script concede por cable los permisos difíciles: estadísticas de uso,
dibujar sobre otras apps, servicio de accesibilidad, administrador de dispositivo
y batería sin límite. Te dirá al final cuáles han quedado bien.

Si alguno sale como `NO`, actívalo a mano en la tablet desde la propia app
(los botones numerados se ponen verdes cuando están listos).

---

## Paso 4 · Configurar la app en la tablet

Abre **Guardián Familiar** en la tablet:

1. Apunta el **código de la tablet** que aparece arriba (8 letras).
2. En **CONEXIÓN CON TU PROYECTO**, pega el bloque `firebaseConfig` del paso 1.3,
   entero y tal cual → *Guardar configuración*. Debe salir el nombre de tu proyecto.
3. Escribe el **correo y la contraseña** del paso 1.2 → *Vincular con el panel*.
4. Pon un **PIN** de 4 a 8 dígitos → *Guardar PIN*.
   Es el que desbloquea la pantalla de bloqueo. **No lo olvides.**
5. Comprueba que los seis botones están en verde.
6. Pulsa **ACTIVAR PROTECCIÓN**.

Prueba el botón *Probar pantalla de bloqueo*: debe aparecer la pantalla azul oscuro.
Para salir, mantén pulsada **la esquina inferior derecha** y escribe tu PIN.

---

## Paso 5 · Publicar tu panel

### Opción A — Firebase Hosting (recomendada)

Te da una dirección propia con HTTPS, accesible desde cualquier sitio. Gratis.

```powershell
npm install -g firebase-tools
cd ControlParental
firebase login
firebase use --add            # elige tu proyecto
firebase deploy
```

Al terminar te dará una URL del tipo `https://guardian-familiar.web.app`.

Ábrela, despliega **Configurar proyecto** y pega ahí el mismo bloque
`firebaseConfig` del paso 1.3. Se guarda en tu navegador, no en el código.
Ábrela en tu teléfono y, en el menú del navegador, elige
**Añadir a pantalla de inicio**: a partir de ahí se abre como una app más.

### Opción B — probarlo en el PC primero

```powershell
cd ControlParental\panel-web
npx serve .
```

Y abre la dirección que te indique. Útil para comprobar que todo funciona antes de publicar.

> No vale abrir `index.html` con doble clic: el navegador bloquea los módulos
> de JavaScript en archivos locales. Tiene que servirse por http.

---

## Uso del día a día

Entras en el panel y ya está todo delante:

- **Bloquear ahora** / **Desbloquear** — los dos botones grandes de arriba.
- **+15 min**, **+30 min**, **+1 hora** — tiempo extra de premio. Levanta el bloqueo
  si estaba bloqueada por falta de tiempo.
- **Quitar extra** — anula el tiempo regalado hoy.
- Pestaña **Reglas** — límites y horarios. Recuerda pulsar *Guardar reglas*.
- Pestaña **Apps** — bloquear apps sueltas o poner minutos por app.
  Si activas *solo puede abrir las apps que yo marque*, los botones pasan a
  ser "Permitir" en vez de "Bloquear".
- Pestaña **Uso** — gráficas de hoy y de la semana.
- Pestaña **Avisos** — intentos de abrir apps prohibidas o de tocar los Ajustes.

---

## Si algo no funciona

| Qué pasa | Qué mirar |
|---|---|
| El panel dice "Ninguna tablet vinculada" | En la tablet, pulsa *Vincular con el panel*. Correo y contraseña deben ser exactamente los mismos que usas en el panel. |
| El panel no deja entrar | ¿Activaste Correo/contraseña en Authentication y creaste el usuario? (paso 1.2) |
| Las órdenes no llegan a la tablet | Mira la pestaña Estado: si dice "Sin conexión", la tablet está apagada o sin internet. Las órdenes se aplican en cuanto vuelva. |
| El bloqueo se puede quitar con el botón de inicio | Falta el permiso de *dibujar sobre otras apps*. Vuelve a ejecutar `2-permisos.ps1`. |
| Las estadísticas salen vacías | Falta el permiso de *acceso al uso*. Igual: `2-permisos.ps1`. |
| El servicio se para solo al rato | Falta quitar el límite de batería. En tablets Xiaomi, Samsung, Huawei y Oppo hay además un ajuste propio de "inicio automático" o "ahorro de energía" que hay que permitir a mano. |
| Quiero quitarlo todo | `3-quitar.ps1`. Una desinstalación normal falla por el administrador de dispositivo. |
| Ver qué está fallando | `4-ver-registro.ps1` con la tablet conectada. |

---

## Hasta dónde llega (y hasta dónde no)

Conviene que lo sepas con claridad:

**Aguanta bien:** el botón de inicio, cambiar de app, apagar y encender la pantalla,
reiniciar la tablet, quedarse sin internet, y el intento de entrar en los Ajustes
para desactivar el Guardián (lo detecta y te avisa).

**No es inviolable.** Como la tablet ya estaba configurada con cuentas, la app está
instalada en modo normal. Alguien con conocimientos podría arrancarla en modo seguro
o hacer un reseteo de fábrica desde el menú de recuperación. Para una niña pequeña
esto sobra de largo.

**Si algún día quieres blindarlo del todo:** haz un reseteo de fábrica de la tablet,
y *antes* de añadir ninguna cuenta de Google, ejecuta por USB:

```
adb shell dpm set-device-owner com.hogar.guardian/.AdminReceiver
```

En modo "device owner" la app no se puede desinstalar ni desactivar de ninguna forma,
ni siquiera desde los Ajustes. Dímelo y adapto la app para aprovechar ese modo
(bloquear la Play Store, ocultar apps del todo, modo quiosco).

**Una recomendación, no técnica:** que la niña sepa que la tablet tiene horarios y
límites, aunque no sepa cómo funcionan por dentro. Un límite que se entiende se
pelea mucho menos que uno que parece una avería.

---

## Cómo está organizado

```
ControlParental\
├─ LEEME.md                  ← esto
├─ firebase.json             ← configuración de publicación del panel
├─ database.rules.json       ← reglas de seguridad de la base de datos
│
├─ app-tablet\               ← la app de Android (ábrela con Android Studio)
│  └─ app\src\main\
│     ├─ AndroidManifest.xml
│     ├─ java\com\hogar\guardian\
│     │   ├─ GuardianService.kt   El servicio permanente: revisa las reglas cada 30 s
│     │   ├─ Bloqueo.kt           La pantalla de bloqueo y su teclado de PIN
│     │   ├─ WatchService.kt      Vigila qué app se abre y protege los Ajustes
│     │   ├─ FirebaseBridge.kt    La conexión con tu panel
│     │   ├─ Reglas.kt            Qué se permite y qué no, y cuándo
│     │   ├─ UsoApps.kt           Las estadísticas de uso
│     │   ├─ MainActivity.kt      La pantalla de configuración (con PIN)
│     │   └─ ...
│     └─ res\                 Pantallas e iconos
│
├─ panel-web\                ← tu panel (se publica en Firebase Hosting)
│  ├─ index.html
│  ├─ app.js
│  ├─ styles.css
│  └─ firebase-config.js     ← AQUÍ van tus datos de Firebase
│
└─ scripts\                  ← automatizaciones por USB
   ├─ 0-comprobar.ps1        ← ejecuta este primero
   ├─ 1-instalar.ps1
   ├─ 2-permisos.ps1
   ├─ 3-quitar.ps1
   └─ 4-ver-registro.ps1
```
