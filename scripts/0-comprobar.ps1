<#
    Comprueba que este equipo tiene todo lo necesario antes de compilar.
    Ejecutalo el primero, en el PC de casa.
    No instala ni cambia nada: solo mira y te dice que falta.
#>
$ErrorActionPreference = "Continue"

$proyecto = Split-Path $PSScriptRoot -Parent
$fallos = 0
$avisos = 0

function Bien($t)  { Write-Host ("  [OK]    " + $t) -ForegroundColor Green }
function Mal($t)   { Write-Host ("  [FALTA] " + $t) -ForegroundColor Red;    $script:fallos++ }
function Ojo($t)   { Write-Host ("  [AVISO] " + $t) -ForegroundColor Yellow; $script:avisos++ }

Write-Host ""
Write-Host "=== Comprobacion del equipo ===" -ForegroundColor Cyan
Write-Host ""

# ---------- 1. Android Studio ----------
Write-Host "Android Studio (solo si compilas aqui, no en la nube)" -ForegroundColor White
$studio = @(
    "$env:ProgramFiles\Android\Android Studio\bin\studio64.exe",
    "${env:ProgramFiles(x86)}\Android\Android Studio\bin\studio64.exe",
    "$env:LOCALAPPDATA\Programs\Android Studio\bin\studio64.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1

if ($studio) { Bien "Instalado en $studio" }
else { Ojo "No esta. Solo hace falta para compilar en este PC: https://developer.android.com/studio
           Si compilas por GitHub Actions, no lo necesitas." }

# ---------- 2. Java ----------
Write-Host ""
Write-Host "Java (JDK)" -ForegroundColor White
$java = Get-Command java -ErrorAction SilentlyContinue
$jbr = @(
    "$env:ProgramFiles\Android\Android Studio\jbr\bin\java.exe",
    "$env:LOCALAPPDATA\Programs\Android Studio\jbr\bin\java.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1

if ($java) {
    $v = (& java -version 2>&1 | Select-Object -First 1)
    Bien "En el PATH: $v"
} elseif ($jbr) {
    Bien "El que trae Android Studio: $jbr"
    Ojo "No esta en el PATH, pero Android Studio lo usa igual. Para los scripts, compila desde Studio."
} else {
    Ojo "No hay Java. Solo hace falta para compilar aqui; viene dentro de Android Studio."
}

# ---------- 3. SDK de Android ----------
Write-Host ""
Write-Host "SDK de Android" -ForegroundColor White
$sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk") |
       Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if ($sdk) {
    Bien "En $sdk"
    $plats = Get-ChildItem "$sdk\platforms" -ErrorAction SilentlyContinue
    if ($plats) { Bien ("Plataformas: " + (($plats | ForEach-Object { $_.Name }) -join ", ")) }
    else { Ojo "Sin plataformas descargadas. Android Studio las bajara al abrir el proyecto." }
} else {
    Ojo "No encuentro el SDK. Android Studio lo instala la primera vez que lo abres."
}

# ---------- 4. ADB ----------
Write-Host ""
Write-Host "ADB (comunicacion con la tablet)" -ForegroundColor White
$adb = @(
    "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
    "$env:ANDROID_HOME\platform-tools\adb.exe",
    "$sdk\platform-tools\adb.exe"
) | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $adb) { $c = Get-Command adb -ErrorAction SilentlyContinue; if ($c) { $adb = $c.Source } }

if ($adb) {
    Bien "En $adb"
    $devs = & $adb devices 2>$null | Select-Object -Skip 1 | Where-Object { $_ -match "\S" }
    $ok = $devs | Where-Object { $_ -match "\sdevice$" }
    if ($ok) {
        Bien "Tablet conectada y autorizada"
        $m = (& $adb shell getprop ro.product.model 2>$null).Trim()
        $v = (& $adb shell getprop ro.build.version.release 2>$null).Trim()
        Bien "  -> $m, Android $v"
    } elseif ($devs -match "unauthorized") {
        Ojo "La tablet esta conectada pero NO autorizada: desbloqueala y acepta 'Permitir depuracion USB'."
    } else {
        Ojo "No hay tablet conectada. Puedes conectarla mas tarde, en el paso de instalar."
    }
} else {
    Ojo "No encuentro adb. Viene con el SDK de Android Studio."
}

# ---------- 5. Archivos del proyecto ----------
Write-Host ""
Write-Host "Archivos del proyecto" -ForegroundColor White

$ws = Join-Path $proyecto ".github\workflows\compilar-apk.yml"
if (Test-Path $ws) { Bien "Receta de compilacion en la nube presente" }
else { Ojo "Falta .github\workflows\compilar-apk.yml (solo si quieres compilar por GitHub)" }

$gradle = Join-Path $proyecto "app-tablet\app\build.gradle.kts"
if (Test-Path $gradle) {
    if ((Get-Content $gradle -Raw) -match 'id\("com\.google\.gms\.google-services"\)') {
        Mal "build.gradle.kts todavia pide el plugin google-services"
    } else {
        Bien "No hace falta google-services.json: la configuracion se pega en la tablet"
    }
} else {
    Mal "Falta app-tablet\app\build.gradle.kts"
}

$cfg = Join-Path $proyecto "panel-web\firebase-config.js"
if (Test-Path $cfg) {
    if ((Get-Content $cfg -Raw) -match "PEGA_AQUI") {
        Ojo "firebase-config.js es de la version antigua; la nueva pide los datos en el panel"
    } else {
        Bien "Panel web listo (los datos de Firebase se pegan desde el navegador)"
    }
} else {
    Mal "Falta panel-web\firebase-config.js"
}

# ---------- 6. Node, solo para publicar el panel ----------
Write-Host ""
Write-Host "Node.js (solo hace falta para publicar el panel)" -ForegroundColor White
$node = Get-Command node -ErrorAction SilentlyContinue
if ($node) { Bien "Instalado: $(& node -v)" }
else { Ojo "No esta. Lo necesitaras solo en el paso 5 (publicar el panel): https://nodejs.org" }

# ---------- Resumen ----------
Write-Host ""
Write-Host "=== Resumen ===" -ForegroundColor Cyan
if ($fallos -eq 0) {
    Write-Host "Nada que falte." -ForegroundColor Green
    Write-Host "Para compilar sin PC: sigue DESDE-EL-MOVIL.md (GitHub Actions)." -ForegroundColor Green
    Write-Host "Para compilar aqui: abre app-tablet en Android Studio y pulsa Run." -ForegroundColor Green
} else {
    Write-Host "$fallos cosa(s) por resolver antes de compilar." -ForegroundColor Red
    Write-Host "Mira las lineas en rojo de arriba. El LEEME.md las explica paso a paso." -ForegroundColor Yellow
}
if ($avisos -gt 0) { Write-Host "$avisos aviso(s): no impiden compilar." -ForegroundColor Yellow }
Write-Host ""
