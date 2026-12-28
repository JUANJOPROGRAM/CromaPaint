# Sincroniza la web, publica la app con .NET incluido y crea el instalador en salida\.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
& .\sincronizar-web.ps1
if (Test-Path publicado) { Remove-Item publicado -Recurse -Force }
dotnet publish src -c Release -r win-x64 --self-contained -p:DebugType=none -o publicado -v q
if ($LASTEXITCODE) { throw 'La publicación falló' }
$iscc = "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe", "${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe" | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $iscc) { throw 'Falta Inno Setup 6' }
& $iscc /Q instalador\CromaPaint.iss
if ($LASTEXITCODE) { throw 'Inno Setup falló' }
Get-ChildItem salida\*.exe | Select-Object Name, @{ n = 'MB'; e = { [math]::Round($_.Length / 1MB, 1) } }
