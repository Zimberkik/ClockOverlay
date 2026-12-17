param(
    [string]$Version = '2.0.0',
    [switch]$SkipRuntime,
    [switch]$Zip
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$build = Join-Path $root 'build'
$dist = Join-Path $root 'dist'
$assets = Join-Path $root 'assets'
$src = Join-Path $root 'src\ClockOverlay.java'
$jnative = Join-Path $root 'lib-JNativeHook.jar'

if (-not (Test-Path $jnative)) { throw "нет lib-JNativeHook.jar" }
if (-not (Test-Path (Join-Path $assets 'icon.ico'))) { & (Join-Path $root 'make-icon.ps1') }

Write-Host '== clean ==' -ForegroundColor Cyan
Remove-Item -Recurse -Force (Join-Path $build 'classes') -ErrorAction SilentlyContinue
Remove-Item -Recurse -Force (Join-Path $build 'input') -ErrorAction SilentlyContinue
Remove-Item -Recurse -Force $dist -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path (Join-Path $build 'classes'), (Join-Path $build 'input'), $dist | Out-Null

Write-Host '== распаковка JNativeHook в fat jar ==' -ForegroundColor Cyan
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::ExtractToDirectory($jnative, (Join-Path $build 'classes'))
Remove-Item -Force (Join-Path $build 'classes\META-INF\MANIFEST.MF') -ErrorAction SilentlyContinue

Write-Host '== javac ==' -ForegroundColor Cyan
& javac -encoding UTF-8 -d (Join-Path $build 'classes') -cp $jnative $src
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '== jar ==' -ForegroundColor Cyan
$jarPath = Join-Path $build 'input\ClockOverlay.jar'
& jar --create --file $jarPath --main-class ClockOverlay -C (Join-Path $build 'classes') .
if ($LASTEXITCODE -ne 0) { throw 'jar failed' }

if (-not $SkipRuntime) {
    Write-Host '== jlink ==' -ForegroundColor Cyan
    $runtime = Join-Path $build 'runtime'
    Remove-Item -Recurse -Force $runtime -ErrorAction SilentlyContinue
    & jlink --add-modules java.base,java.desktop,java.logging --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output $runtime
    if ($LASTEXITCODE -ne 0) { throw 'jlink failed' }
}

Write-Host '== jpackage ==' -ForegroundColor Cyan
$runtime = Join-Path $build 'runtime'
if (-not (Test-Path $runtime)) { throw 'нет runtime, запусти без -SkipRuntime' }
& jpackage --type app-image --name ClockOverlay --app-version $Version `
    --input (Join-Path $build 'input') --main-jar ClockOverlay.jar --main-class ClockOverlay `
    --runtime-image $runtime --icon (Join-Path $assets 'icon.ico') `
    --vendor 'ZimSoft' --description 'Мини-часы поверх всех окон' `
    --java-options '-XX:ActiveProcessorCount=2' `
    --dest $dist
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed' }

$exe = Join-Path $dist 'ClockOverlay\ClockOverlay.exe'
Write-Host ("exe: {0} ({1:N1} MB)" -f $exe, ((Get-Item $exe).Length / 1MB)) -ForegroundColor Green
$sizeMb = (Get-ChildItem (Join-Path $dist 'ClockOverlay') -Recurse | Measure-Object Length -Sum).Sum / 1MB
Write-Host ("app-image: {0:N1} MB" -f $sizeMb) -ForegroundColor Green

if ($Zip) {
    Write-Host '== zip ==' -ForegroundColor Cyan
    $zipPath = Join-Path $dist ("ClockOverlay-{0}-win-x64.zip" -f $Version)
    Compress-Archive -Path (Join-Path $dist 'ClockOverlay') -DestinationPath $zipPath -CompressionLevel Optimal
    Write-Host ("zip: {0} ({1:N1} MB)" -f $zipPath, ((Get-Item $zipPath).Length / 1MB)) -ForegroundColor Green
}
