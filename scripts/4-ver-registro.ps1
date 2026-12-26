<#
    Muestra en vivo lo que hace la app. Util si algo no funciona.
    Dejalo abierto mientras pruebas en la tablet. Ctrl+C para salir.
#>
. "$PSScriptRoot\_comun.ps1"

$adb = Get-Adb
Test-Tablet $adb
Write-Host ""
Write-Host "Mostrando el registro del Guardian. Ctrl+C para salir." -ForegroundColor Cyan
Write-Host ""

& $adb logcat -c
& $adb logcat GuardianBridge:V AndroidRuntime:E "*:S"
