param([string]$Version = "2.1.1")
$ErrorActionPreference = "Stop"

$root  = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$setup = Join-Path $root "setup"
$build = Join-Path $root "dist\ClockOverlay"
$out   = Join-Path $setup "out"
$tmp   = Join-Path $env:TEMP "clockoverlay-setup-build"
$csc   = "C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
$ico   = Join-Path $root "assets\icon.ico"

Add-Type -AssemblyName System.IO.Compression.FileSystem

function Zip-Dir([string]$dir, [string]$zip) {
    if (Test-Path $zip) { Remove-Item $zip -Force }
    [IO.Compression.ZipFile]::CreateFromDirectory($dir, $zip, [IO.Compression.CompressionLevel]::Optimal, $false)
}

if (-not (Test-Path (Join-Path $build "ClockOverlay.exe"))) { throw "нет сборки: $build" }
New-Item -ItemType Directory -Force -Path $tmp | Out-Null
New-Item -ItemType Directory -Force -Path $out | Out-Null

Write-Host "== uninstaller"
& $csc /nologo /target:winexe /win32icon:"$ico" /out:"$(Join-Path $out 'ClockOverlayUninstall.exe')" (Join-Path $setup "src\Uninstall.cs")
if ($LASTEXITCODE -ne 0) { throw "uninstaller compile failed" }

# payload: чистая app-image + деинсталлятор + README
$payload = Join-Path $tmp "payload"
if (Test-Path $payload) { Remove-Item $payload -Recurse -Force }
Copy-Item $build $payload -Recurse -Force
Copy-Item (Join-Path $out "ClockOverlayUninstall.exe") $payload -Force
Copy-Item (Join-Path $root "README.md") $payload -Force
$payloadZip = Join-Path $tmp "payload.zip"
Write-Host "== payload zip"
Zip-Dir $payload $payloadZip

Write-Host "== setup"
& $csc /nologo /target:winexe /win32icon:"$ico" `
    /r:System.IO.Compression.dll /r:System.IO.Compression.FileSystem.dll `
    /resource:"$payloadZip,payload.zip" `
    /resource:"$ico,appicon.ico" `
    /out:"$(Join-Path $out ("ClockOverlay-Setup-" + $Version + ".exe"))" (Join-Path $setup "src\Setup.cs")
if ($LASTEXITCODE -ne 0) { throw "setup compile failed" }

Remove-Item $payload -Recurse -Force
Write-Host "SETUP DONE"
Get-ChildItem $out | Select-Object Name, Length | Format-Table -AutoSize