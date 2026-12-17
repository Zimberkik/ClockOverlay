param(
    [string]$Target = 'C:\Apps\ClockOverlay',
    [switch]$NoAutostart,
    [switch]$NoLaunch
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$newBuild = Join-Path $root 'dist\ClockOverlay'
$backups = Join-Path $root 'backups'
$stamp = Get-Date -Format 'yyyy-MM-dd-HHmm'

if (-not (Test-Path (Join-Path $newBuild 'ClockOverlay.exe'))) { throw "нет сборки: $newBuild" }
New-Item -ItemType Directory -Force -Path $backups | Out-Null

Write-Host '== стоп старых процессов ==' -ForegroundColor Cyan
Get-Process ClockOverlay -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Milliseconds 900

Write-Host '== снятие старого автозапуска ==' -ForegroundColor Cyan
$lnk = Join-Path ([Environment]::GetFolderPath('Startup')) 'ClockOverlay.lnk'
if (Test-Path -LiteralPath $lnk) {
    Copy-Item -LiteralPath $lnk -Destination (Join-Path $backups ("ClockOverlay.lnk.{0}.bak" -f $stamp)) -Force
    Remove-Item -LiteralPath $lnk -Force
    Write-Host '  ярлык из Startup убран (бэкап есть)'
}
$runKey = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run'
if (Get-ItemProperty -Path $runKey -Name ClockOverlay -ErrorAction SilentlyContinue) {
    Remove-ItemProperty -Path $runKey -Name ClockOverlay
    Write-Host '  старая запись Run убрана'
}

Write-Host '== бэкап старой установки ==' -ForegroundColor Cyan
if (Test-Path -LiteralPath $Target) {
    $bak = Join-Path $backups ("old-install-{0}" -f $stamp)
    Move-Item -LiteralPath $Target -Destination $bak
    Write-Host ("  {0} -> {1}" -f $Target, $bak)
}

Write-Host '== копирование новой сборки ==' -ForegroundColor Cyan
Copy-Item -LiteralPath $newBuild -Destination $Target -Recurse -Force
Write-Host ("  {0}" -f (Join-Path $Target 'ClockOverlay.exe'))

if (-not $NoAutostart) {
    Write-Host '== автозапуск ==' -ForegroundColor Cyan
    $value = '"{0}" --startup' -f (Join-Path $Target 'ClockOverlay.exe')
    New-ItemProperty -Path $runKey -Name ClockOverlay -Value $value -PropertyType String -Force | Out-Null
    Write-Host ("  Run: {0}" -f $value)
}

if (-not $NoLaunch) {
    Write-Host '== запуск ==' -ForegroundColor Cyan
    Start-Process (Join-Path $Target 'ClockOverlay.exe')
}
Write-Host 'готово' -ForegroundColor Green
