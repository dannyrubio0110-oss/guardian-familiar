<#
    Compila la app y la instala en la tablet conectada por USB.
    Uso:  click derecho > Ejecutar con PowerShell
          o bien:  powershell -ExecutionPolicy Bypass -File 1-instalar.ps1
#>
. "$PSScriptRoot\_comun.ps1"

$proyecto = Join-Path (Split-Path $PSScriptRoot -Parent) "app-tablet"
Write-Host "=== Guardian Familiar - instalacion ===" -ForegroundColor Cyan
Write-Host ""

# (Ya no hace falta google-services.json: los datos de Firebase se escriben
#  en la propia tablet, en la pantalla de configuracion de la app.)

# --- 2. Compilar ---
Push-Location $proyecto
try {
    $gradlew = Join-Path $proyecto "gradlew.bat"
    if (Test-Path $gradlew) {
        Write-Host "Compilando con el wrapper del proyecto..." -ForegroundColor Cyan
        & $gradlew assembleDebug --console=plain
    } else {
        $g = Get-Command gradle -ErrorAction SilentlyContinue
        if (-not $g) {
            Write-Host "No hay gradlew.bat ni gradle instalado." -ForegroundColor Red
            Write-Host "Lo mas comodo: abre la carpeta app-tablet en Android Studio una vez." -ForegroundColor Yellow
            Write-Host "Studio creara el wrapper solo y ya podras usar este script."
            exit 1
        }
        Write-Host "Compilando con el gradle del sistema..." -ForegroundColor Cyan
        & gradle assembleDebug --console=plain
    }
    if ($LASTEXITCODE -ne 0) { throw "La compilacion ha fallado." }
} finally {
    Pop-Location
}

$apk = Join-Path $proyecto "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $apk)) { throw "No encuentro el APK en $apk" }
Write-Host "APK listo." -ForegroundColor Green

# --- 3. Instalar ---
$adb = Get-Adb
Test-Tablet $adb
Show-Info $adb | Out-Null

Write-Host ""
Write-Host "Instalando en la tablet..." -ForegroundColor Cyan
& $adb install -r -g $apk
if ($LASTEXITCODE -ne 0) {
    Write-Host "Reintentando tras desinstalar la version anterior..." -ForegroundColor Yellow
    & $adb shell dpm remove-active-admin $ADMIN 2>$null
    & $adb uninstall $PKG 2>$null
    & $adb install -g $apk
    if ($LASTEXITCODE -ne 0) { throw "No se pudo instalar." }
}

Write-Host ""
Write-Host "Instalada correctamente." -ForegroundColor Green
Write-Host "Ahora ejecuta:  2-permisos.ps1" -ForegroundColor Cyan
