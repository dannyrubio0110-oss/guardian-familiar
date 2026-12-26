<#
    Concede por USB todos los permisos especiales que la app necesita.
    Esto ahorra ir tocando menus en la tablet, y algunos permisos
    (como el acceso al uso) quedan mejor concedidos por aqui.
#>
. "$PSScriptRoot\_comun.ps1"

$adb = Get-Adb
Test-Tablet $adb
$api = Show-Info $adb
Write-Host ""

$instalada = & $adb shell pm list packages $PKG
if (-not $instalada) {
    Write-Host "La app no esta instalada. Ejecuta antes 1-instalar.ps1" -ForegroundColor Red
    exit 1
}

function Paso($texto, $bloque) {
    Write-Host ("  " + $texto.PadRight(42)) -NoNewline
    try {
        & $bloque | Out-Null
        Write-Host "OK" -ForegroundColor Green
    } catch {
        Write-Host "falló" -ForegroundColor Yellow
    }
}

Write-Host "Concediendo permisos:" -ForegroundColor Cyan

Paso "Ver estadisticas de uso" {
    & $adb shell appops set $PKG GET_USAGE_STATS allow
}

Paso "Dibujar sobre otras apps" {
    & $adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
}

Paso "Arrancar en segundo plano" {
    & $adb shell appops set $PKG START_FOREGROUND allow
}

Paso "Sin limite de bateria" {
    & $adb shell dumpsys deviceidle whitelist +$PKG
}

if ($api -ge 33) {
    Paso "Enviar notificaciones" {
        & $adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
    }
}

Paso "Administrador de dispositivo" {
    & $adb shell dpm set-active-admin $ADMIN
}

# --- Modo fuerte: dueño del dispositivo ---
# Solo funciona en una tablet recien formateada y SIN ninguna cuenta anadida.
# Si falla, no pasa nada: la app sigue funcionando en modo normal.
Write-Host ("  " + "Modo fuerte (dueno del dispositivo)".PadRight(42)) -NoNewline
$yaDueno = (& $adb shell dpm list-owners 2>$null) -join " "
if ($yaDueno -like "*$PKG*") {
    Write-Host "ya lo era" -ForegroundColor Green
} else {
    $r = (& $adb shell dpm set-device-owner $ADMIN 2>&1) -join " "
    if ($r -like "*Success*") {
        Write-Host "OK" -ForegroundColor Green
    } else {
        Write-Host "no se pudo" -ForegroundColor Yellow
        Write-Host "    Motivo: $r" -ForegroundColor DarkGray
        Write-Host "    Suele ser porque la tablet ya tiene una cuenta anadida." -ForegroundColor DarkGray
        Write-Host "    Se arregla formateando y haciendo esto ANTES de anadir cuentas." -ForegroundColor DarkGray
    }
}

# --- Accesibilidad: hay que anadirse a la lista, sin borrar lo que ya hubiera ---
Write-Host ("  " + "Servicio de accesibilidad".PadRight(42)) -NoNewline
try {
    $actuales = (& $adb shell settings get secure enabled_accessibility_services).Trim()
    if ($actuales -eq "null" -or [string]::IsNullOrWhiteSpace($actuales)) {
        $nuevos = $ACC
    } elseif ($actuales -like "*$ACC*") {
        $nuevos = $actuales
    } else {
        $nuevos = "$actuales`:$ACC"
    }
    & $adb shell settings put secure enabled_accessibility_services $nuevos | Out-Null
    & $adb shell settings put secure accessibility_enabled 1 | Out-Null
    Write-Host "OK" -ForegroundColor Green
} catch {
    Write-Host "falló - actívalo a mano en Ajustes" -ForegroundColor Yellow
}

Write-Host ""
Write-Host "Comprobando como ha quedado:" -ForegroundColor Cyan
$acc = (& $adb shell settings get secure enabled_accessibility_services).Trim()
$admins = & $adb shell dpm list-owners 2>$null

Write-Host ("  Accesibilidad activa:  " + $(if ($acc -like "*$PKG*") { "si" } else { "NO" }))
Write-Host ("  Uso de apps:           " + $(
    $r = & $adb shell appops get $PKG GET_USAGE_STATS
    if ($r -like "*allow*") { "si" } else { "NO" }))
Write-Host ("  Sobre otras apps:      " + $(
    $r = & $adb shell appops get $PKG SYSTEM_ALERT_WINDOW
    if ($r -like "*allow*") { "si" } else { "NO" }))
Write-Host ("  Modo fuerte:           " + $(if ($admins -like "*$PKG*") { "SI - control total" } else { "no - modo normal" }))

Write-Host ""
Write-Host "Listo. Ahora abre la app en la tablet para:" -ForegroundColor Green
Write-Host "  - poner tu PIN,"
Write-Host "  - escribir el correo y la contrasena de la cuenta del panel,"
Write-Host "  - y pulsar ACTIVAR PROTECCION."
