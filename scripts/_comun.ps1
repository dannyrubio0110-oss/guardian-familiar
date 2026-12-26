# Funciones compartidas por los demas scripts.
$ErrorActionPreference = "Stop"

$global:PKG   = "com.hogar.guardian"
$global:ADMIN = "com.hogar.guardian/.AdminReceiver"
$global:ACC   = "com.hogar.guardian/com.hogar.guardian.WatchService"

function Get-Adb {
    $candidatos = @(
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
        "$env:ANDROID_HOME\platform-tools\adb.exe",
        "$env:ANDROID_SDK_ROOT\platform-tools\adb.exe",
        "$env:ProgramFiles\Android\Android Studio\platform-tools\adb.exe"
    )
    foreach ($c in $candidatos) { if ($c -and (Test-Path $c)) { return $c } }
    $enPath = Get-Command adb -ErrorAction SilentlyContinue
    if ($enPath) { return $enPath.Source }
    throw "No encuentro adb.exe. Instala Android Studio o las Platform Tools."
}

function Test-Tablet($adb) {
    $salida = & $adb devices
    $lineas = $salida | Select-Object -Skip 1 | Where-Object { $_ -match "\S" }
    $conectados = $lineas | Where-Object { $_ -match "\sdevice$" }
    if (-not $conectados) {
        Write-Host ""
        Write-Host "No hay ninguna tablet conectada." -ForegroundColor Red
        Write-Host "Comprueba que:" -ForegroundColor Yellow
        Write-Host "  1. El cable USB transfiere datos (no es solo de carga)."
        Write-Host "  2. La depuracion USB esta activada en Opciones de desarrollador."
        Write-Host "  3. Has aceptado el aviso 'Permitir depuracion USB' en la tablet."
        if ($lineas -match "unauthorized") {
            Write-Host "  -> La tablet aparece como NO AUTORIZADA: desbloqueala y acepta el aviso." -ForegroundColor Yellow
        }
        throw "Sin tablet conectada."
    }
    $n = ($conectados | Measure-Object).Count
    if ($n -gt 1) { throw "Hay $n dispositivos conectados. Deja solo la tablet." }
    Write-Host "Tablet detectada." -ForegroundColor Green
}

function Show-Info($adb) {
    $marca   = (& $adb shell getprop ro.product.manufacturer).Trim()
    $modelo  = (& $adb shell getprop ro.product.model).Trim()
    $version = (& $adb shell getprop ro.build.version.release).Trim()
    $api     = (& $adb shell getprop ro.build.version.sdk).Trim()
    Write-Host "  $marca $modelo - Android $version (API $api)" -ForegroundColor Cyan
    return [int]$api
}
