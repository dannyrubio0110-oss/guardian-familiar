<#
    Desinstala el Guardian del todo.
    Hace falta este script porque, con el administrador de dispositivo activo,
    una desinstalacion normal da error.
#>
. "$PSScriptRoot\_comun.ps1"

$adb = Get-Adb
Test-Tablet $adb
Write-Host ""

$r = Read-Host "Esto quitara el Guardian de la tablet. Escribe SI para continuar"
if ($r -ne "SI") { Write-Host "Cancelado."; exit 0 }

Write-Host "Quitando administrador de dispositivo..." -ForegroundColor Cyan
& $adb shell dpm remove-active-admin $ADMIN 2>$null

Write-Host "Desactivando accesibilidad..." -ForegroundColor Cyan
$actuales = (& $adb shell settings get secure enabled_accessibility_services).Trim()
if ($actuales -and $actuales -ne "null") {
    $limpio = ($actuales -split ":" | Where-Object { $_ -notlike "*$PKG*" }) -join ":"
    & $adb shell settings put secure enabled_accessibility_services "$limpio" | Out-Null
}

Write-Host "Quitando de la lista de bateria..." -ForegroundColor Cyan
& $adb shell dumpsys deviceidle whitelist -$PKG 2>$null

Write-Host "Desinstalando..." -ForegroundColor Cyan
& $adb uninstall $PKG

Write-Host ""
Write-Host "Guardian retirado de la tablet." -ForegroundColor Green
