# Instalarlo todo desde el móvil, sin tocar el PC de casa

Sí se puede. La única razón por la que hacía falta un PC era compilar la app,
y eso lo hacemos ahora en los servidores de GitHub, gratis.

**Lo que necesitas:** tu móvil, la tablet, y una cuenta de GitHub (gratis).
**Tiempo:** alrededor de una hora, casi todo esperando.

> ### ¿Vas a formatear la tablet?
> Entonces sigue **[FORMATEAR-Y-MODO-FUERTE.md](FORMATEAR-Y-MODO-FUERTE.md)**,
> que aprovecha el formateo para instalar la app en modo fuerte: imposible de
> desinstalar y con las apps prohibidas apagadas de verdad.
> Ese documento te traerá aquí para los pasos de compilar y publicar el panel.

> **No necesitas:** ni Android Studio, ni Java, ni cable USB, ni ADB, ni el PC.
> Todos los permisos especiales se pueden dar a mano desde la propia tablet.
> Los scripts de la carpeta `scripts\` son solo un atajo para cuando tengas PC.

---

## Resumen de los pasos

| # | Dónde | Qué haces |
|---|-------|-----------|
| 1 | PC de ahora | Subir el proyecto a GitHub (una sola vez) |
| 2 | Móvil | Crear el proyecto de Firebase |
| 3 | Móvil | Pulsar el botón de compilar y esperar |
| 4 | Tablet | Descargar e instalar el APK |
| 5 | Tablet | Dar los permisos a mano |
| 6 | Tablet | Pegar la configuración y activar |
| 7 | Móvil | Publicar el panel |

---

## Paso 1 · Subir el proyecto a GitHub

Esto es lo único que conviene hacer desde un PC, y vale con este, el de ahora
mismo: no hace falta instalar nada, git ya está.

### 1.1 Crear la cuenta y el repositorio

En el navegador (del móvil o de este PC):

1. Entra en https://github.com y crea una cuenta si no la tienes.
2. Pulsa **+** (arriba a la derecha) → **New repository**.
3. Nombre: `guardian-familiar`.
4. Elige **Public**.
5. **No marques** nada de "Add a README" ni ".gitignore". Déjalo vacío.
6. **Create repository**.

> **¿Público o privado?**
> Público es lo más cómodo: las compilaciones son ilimitadas, el panel se puede
> publicar gratis y el APK se descarga de un toque desde la tablet.
> Lo que se hace público es **solo el código**, que ya no contiene nada tuyo:
> ni tu correo, ni tu contraseña, ni las claves de tu Firebase, ni el PIN.
> Todo eso lo escribes tú después, en la tablet y en tu navegador.
>
> Si aun así lo prefieres privado, también funciona, con dos diferencias:
> el panel no se podrá publicar en GitHub Pages (tendrías que usar otro sitio),
> y el APK tendrás que descargarlo en el móvil y pasárselo a la tablet por
> WhatsApp o Google Drive.

### 1.2 Subirlo

En el PC, abre PowerShell en la carpeta del proyecto y ejecuta, cambiando
`TU-USUARIO` por tu nombre de usuario de GitHub:

```powershell
cd $HOME\Desktop\ControlParental
git init -b main
git add .
git commit -m "Guardian Familiar: app de control parental y panel web"
git remote add origin https://github.com/TU-USUARIO/guardian-familiar.git
git push -u origin main
```

La primera vez se abrirá una ventana del navegador para que entres en GitHub.
Acepta y ya está. (Si pide usuario y contraseña en la consola, usa tu nombre de
usuario y un *Personal Access Token* en lugar de la contraseña: GitHub ya no
acepta contraseñas ahí.)

Cuando termine, recarga la página del repositorio en el móvil: deberían verse
las carpetas `app-tablet`, `panel-web` y `scripts`.

**A partir de aquí, todo desde el móvil.**

---

## Paso 2 · Crear el proyecto de Firebase (móvil)

Firebase es el intermediario entre tu móvil y la tablet. Es gratis de sobra para
esto.

### 2.1 El proyecto

1. Entra en https://console.firebase.google.com desde el navegador del móvil.
   Si la página se ve muy apretada, usa el menú de Chrome → **Sitio para
   ordenador**. Va mejor.
2. **Crear un proyecto** → nombre: `guardian-familiar` → siguiente.
3. **Desactiva Google Analytics** (no lo necesitas) → **Crear proyecto**.

### 2.2 La base de datos

1. Menú lateral → **Compilación** → **Realtime Database**.
   Ojo: **Realtime Database**, no *Firestore*. Son cosas distintas.
2. **Crear base de datos** → elige la región más cercana → **Modo bloqueado**
   → **Habilitar**.
3. Pestaña **Reglas** → borra lo que haya y pega esto:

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

4. **Publicar**. Esto hace que solo tú puedas leer y escribir tus datos.

### 2.3 Tu cuenta

1. Menú → **Compilación** → **Authentication** → **Comenzar**.
2. **Correo electrónico/contraseña** → activar el primer interruptor → **Guardar**.
3. Pestaña **Users** → **Agregar usuario** → pon un correo y una contraseña.

Esa pareja correo/contraseña la usarás **dos veces**: en la tablet y en el panel.
No tiene que ser un correo real, pero apúntala bien.

### 2.4 Los datos de conexión

1. Rueda dentada (arriba) → **Configuración del proyecto**.
2. Baja hasta **Tus apps** → icono **</>** (web).
3. Apodo: `panel` → **Registrar app**.
4. Te saldrá un bloque de código parecido a este:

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

**Cópialo entero y guárdalo** donde lo tengas a mano: mándatelo por WhatsApp a ti
mismo, o a la tablet directamente. Lo vas a pegar dos veces (en la tablet y en el
panel), tal cual, sin limpiarlo.

> Si en el bloque no aparece `databaseURL`, no pasa nada: tanto la app como el
> panel la deducen solos a partir del `projectId`.

---

## Paso 3 · Compilar la app en la nube (móvil)

1. Abre tu repositorio en GitHub desde el móvil.
2. Pestaña **Actions**. La primera vez te pedirá confirmar: pulsa
   **I understand my workflows, go ahead and enable them**.
3. En la lista de la izquierda, **Compilar APK** → botón **Run workflow** →
   **Run workflow**.
4. Espera. La primera vez tarda entre 5 y 10 minutos porque se descarga todo.
   Puedes cerrar y volver luego.

Cuando el círculo se ponga **verde**, ya está.

**Si sale en rojo:** entra en la ejecución, toca el paso `Compilar`, copia el
error y mándamelo. Es lo normal en el primer intento y se arregla rápido.

---

## Paso 4 · Instalar el APK en la tablet

**Desde la propia tablet**, en su navegador:

1. Entra en `github.com/TU-USUARIO/guardian-familiar`.
2. En la columna derecha, **Releases** → **Guardian Familiar - última versión**.
3. Toca **guardian-familiar.apk** para descargarlo.
4. Abre la descarga. Android dirá que no permite instalar de fuentes
   desconocidas: pulsa **Ajustes**, activa **Permitir desde esta fuente**, y
   vuelve atrás.
5. **Instalar**.

> Android puede avisar de que "no se ha podido analizar la seguridad de la app".
> Es normal en una app que no viene de Play Store. **Instalar de todos modos**.

*(Si tu repositorio es privado: descarga el APK en el móvil estando dentro de tu
cuenta de GitHub y pásalo a la tablet por WhatsApp o Google Drive.)*

---

## Paso 5 · Dar los permisos (desde la tablet, sin cable)

Abre **Guardián Familiar** en la tablet. Verás seis botones grises. Se vuelven
verdes conforme los concedes. **Dale a cada uno por orden**; cada botón te lleva
directo a la pantalla de Android que toca.

| Botón | Qué buscar al llegar |
|-------|----------------------|
| 1. Mostrar sobre otras apps | Activa el interruptor de *Guardián Familiar* |
| 2. Acceso al uso | Busca *Guardián Familiar* en la lista y actívalo |
| 3. Servicio de accesibilidad | En *Apps instaladas* o *Descargadas*, *Guardián Familiar* → activar → Permitir |
| 4. Administrador de dispositivo | **Activar esta aplicación de administración** |
| 5. Quitar límite de batería | **Permitir** (es lo que evita que Android la duerma) |
| 6. Notificaciones | **Permitir** |

El 3 y el 4 son los importantes: sin ellos la niña podría cerrar la app.

> Algunas marcas (Xiaomi, Samsung, Huawei, Oppo) esconden estos ajustes en sitios
> raros. Si un botón no te lleva a ninguna parte, dime qué tablet es y te digo
> la ruta exacta.

---

## Paso 6 · Configurar y activar (tablet)

Sigue en la app, bajando por la pantalla:

1. **CONEXIÓN CON TU PROYECTO** → pega en el cuadro grande el bloque
   `firebaseConfig` del paso 2.4, entero y tal cual → **Guardar configuración**.
   Debe salir el nombre de tu proyecto.
2. **TU CUENTA** → el correo y la contraseña que creaste en el paso 2.3 →
   **Vincular con el panel**. Debe decir *Vinculada correctamente*.
3. **PIN** → pon tu PIN (de 4 a 8 dígitos) → **Guardar PIN**.
   Es con el que desbloquearás la tablet a mano. **No lo olvides.**
4. **ACTIVAR PROTECCIÓN**.
5. Prueba el botón de **prueba de bloqueo**. Para salir: **mantén pulsada la
   esquina de abajo a la derecha** y escribe el PIN.

---

## Paso 7 · Publicar tu panel (móvil)

El panel es la página desde la que controlas todo. Se publica gratis con GitHub
Pages, sin instalar nada.

1. En tu repositorio → **Settings** → menú lateral **Pages**.
2. En *Source*, elige **Deploy from a branch**.
3. Rama: **main**. Carpeta: **/panel-web**. → **Save**.
4. Espera un par de minutos y recarga: te dará una dirección tipo
   `https://TU-USUARIO.github.io/guardian-familiar/`.

### 7.1 Permitir esa dirección en Firebase

Sin esto no te dejará entrar:

1. Consola de Firebase → **Authentication** → pestaña **Settings** →
   **Dominios autorizados**.
2. **Agregar dominio** → `TU-USUARIO.github.io` → añadir.

### 7.2 Entrar

1. Abre tu dirección en el móvil.
2. Despliega **Configurar proyecto** y pega el mismo bloque `firebaseConfig` →
   **Guardar y recargar**.
3. Entra con el correo y la contraseña del paso 2.3.
4. Menú de Chrome → **Añadir a pantalla de inicio**. Queda como una app.

Ya puedes bloquear la tablet desde cualquier sitio.

---

## Si algo falla

| Qué ves | Qué pasa |
|---------|----------|
| La compilación sale en rojo | Cópiame el texto del paso `Compilar` |
| "No encuentro apiKey, appId ni databaseURL" | Pegaste solo una parte. Copia el bloque entero, desde `apiKey` hasta `appId` |
| En el panel: "La contraseña no coincide" | Es la del usuario que creaste en Authentication, no la de tu cuenta de Google |
| El panel no carga nada tras entrar | Falta añadir tu dominio en Firebase (paso 7.1) |
| La tablet sale como desconectada | Comprueba el permiso 5 (batería) y que la protección está activada |
| El bloqueo se quita cambiando de app | Falta el permiso 1 o el 3 |

---

## Lo que sigue sin poder hacerse sin PC

Nada importante, pero para que lo sepas:

- **Desinstalar la app desde la tablet** sigue requiriendo quitar antes el
  administrador de dispositivo (Ajustes → Seguridad → Administradores). Con PC
  es un comando; sin PC son dos pantallas. Está contado en el `LEEME.md`.
- El **modo Device Owner**, que sería el blindaje total, exige una tablet recién
  reseteada y un cable. No es el caso.
- Los **scripts de la carpeta `scripts\`** solo sirven con PC y cable. Son un
  atajo para los permisos, no hacen nada que no puedas hacer a mano.
