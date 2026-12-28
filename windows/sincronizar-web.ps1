# Trae la última versión de la app web y genera el icono. Úsalo cada vez que cambie la web.
param([string]$Web)
$ErrorActionPreference = 'Stop'
if (-not $Web) {
    # En este equipo la web tiene su carpeta; en el repositorio descargado, está al lado.
    $Web = 'E:\Proyectos Web\CromaPaint\app', (Join-Path $PSScriptRoot '..\web\app') | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not (Test-Path "$Web\index.html")) { throw "No encuentro la web en $Web" }
$target = Join-Path $PSScriptRoot 'src\wwwroot'
robocopy $Web $target /MIR /NJH /NJS /NDL /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy falló ($LASTEXITCODE)" }
$global:LASTEXITCODE = 0

# Un .ico puede llevar dentro el PNG tal cual; Windows lo reduce para los tamaños pequeños.
Add-Type -AssemblyName System.Drawing
$source = [System.Drawing.Image]::FromFile("$Web\icons\icon-512.png")
$images = foreach ($size in 16, 24, 32, 48, 256) {
    $bitmap = New-Object System.Drawing.Bitmap $size, $size
    $g = [System.Drawing.Graphics]::FromImage($bitmap)
    $g.InterpolationMode = 'HighQualityBicubic'; $g.PixelOffsetMode = 'HighQuality'
    $g.DrawImage($source, 0, 0, $size, $size); $g.Dispose()
    $stream = New-Object System.IO.MemoryStream
    $bitmap.Save($stream, [System.Drawing.Imaging.ImageFormat]::Png); $bitmap.Dispose()
    [pscustomobject]@{ Size = $size; Bytes = $stream.ToArray() }
}
$source.Dispose()
$out = New-Object System.IO.BinaryWriter ([System.IO.File]::Create((Join-Path $PSScriptRoot 'src\CromaPaint.ico')))
$out.Write([uint16]0); $out.Write([uint16]1); $out.Write([uint16]$images.Count)
$offset = 6 + 16 * $images.Count
foreach ($i in $images) {
    $out.Write([byte]($i.Size % 256)); $out.Write([byte]($i.Size % 256)); $out.Write([uint16]0)
    $out.Write([uint16]1); $out.Write([uint16]32); $out.Write([uint32]$i.Bytes.Length); $out.Write([uint32]$offset)
    $offset += $i.Bytes.Length
}
foreach ($i in $images) { $out.Write([byte[]]$i.Bytes) }
$out.Dispose()
"Web copiada en $target"
