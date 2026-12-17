# Генерация assets\icon.ico (многоразмерный, PNG-содержимое)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$assets = Join-Path $root 'assets'
New-Item -ItemType Directory -Force -Path $assets | Out-Null

$sizes = @(16, 24, 32, 48, 64, 128, 256)
$pngs = @()

function New-RoundRectPath([single]$x, [single]$y, [single]$w, [single]$h, [single]$r) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $r * 2
    $p.AddArc($x, $y, $d, $d, 180, 90)
    $p.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $p.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $p.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $p.CloseFigure()
    return $p
}

foreach ($s in $sizes) {
    $bmp = New-Object System.Drawing.Bitmap($s, $s, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.Clear([System.Drawing.Color]::Transparent)

    $pad = [Math]::Max(1, [int]($s / 16))
    $box = $s - $pad * 2
    $rad = [Math]::Max(3, [int]($s / 5))

    $path = New-RoundRectPath $pad $pad $box $box $rad
    $bg = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(255, 0x15, 0x1A, 0x1D))
    $g.FillPath($bg, $path)
    $penB = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(255, 0x2A, 0x33, 0x36)), ([single][Math]::Max(1, $s / 32))
    $g.DrawPath($penB, $path)

    $cx = $s / 2.0
    $cy = $s / 2.0
    $r = $box * 0.30
    $penG = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(255, 0xA7, 0x8B, 0xFA)), ([single][Math]::Max(1.5, $s / 14))
    $g.DrawEllipse($penG, [single]($cx - $r), [single]($cy - $r), [single]($r * 2), [single]($r * 2))

    $penW = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(255, 0xF1, 0xF5, 0xF4)), ([single][Math]::Max(1.5, $s / 13))
    $penW.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
    $penW.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
    $g.DrawLine($penW, [single]$cx, [single]$cy, [single]$cx, [single]($cy - $r * 0.62))
    $g.DrawLine($penW, [single]$cx, [single]$cy, [single]($cx + $r * 0.50), [single]$cy)

    $g.Dispose()
    $file = Join-Path $assets ("icon-{0}.png" -f $s)
    $bmp.Save($file, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    $pngs += [pscustomobject]@{ Size = $s; Path = $file }
}

# --- упаковка в ICO ---
$icoPath = Join-Path $assets 'icon.ico'
$fs = [System.IO.File]::Create($icoPath)
$bw = New-Object System.IO.BinaryWriter($fs)

$bw.Write([UInt16]0)                  # reserved
$bw.Write([UInt16]1)                  # type = icon
$bw.Write([UInt16]$pngs.Count)        # count

$offset = 6 + 16 * $pngs.Count
$data = @()
foreach ($p in $pngs) {
    $bytes = [System.IO.File]::ReadAllBytes($p.Path)
    $data += , $bytes
    $dim = if ($p.Size -ge 256) { 0 } else { $p.Size }
    $bw.Write([Byte]$dim)             # width
    $bw.Write([Byte]$dim)             # height
    $bw.Write([Byte]0)                # palette
    $bw.Write([Byte]0)                # reserved
    $bw.Write([UInt16]1)              # planes
    $bw.Write([UInt16]32)             # bpp
    $bw.Write([UInt32]$bytes.Length)  # size
    $bw.Write([UInt32]$offset)        # offset
    $offset += $bytes.Length
}
foreach ($b in $data) { $bw.Write($b) }
$bw.Flush(); $bw.Close(); $fs.Close()

Write-Output ("icon.ico: {0} bytes, sizes: {1}" -f (Get-Item $icoPath).Length, ($sizes -join ','))
