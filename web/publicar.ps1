# Prueba la web y la publica en Cloudflare Pages. La primera vez hace falta: npx wrangler login
# El identificador de la cuenta va en .cuenta-cloudflare, que no se sube al repositorio.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
npm test
if ($LASTEXITCODE) { throw 'Las pruebas fallan: no se publica' }
if (-not $env:CLOUDFLARE_ACCOUNT_ID -and (Test-Path .cuenta-cloudflare)) { $env:CLOUDFLARE_ACCOUNT_ID = (Get-Content .cuenta-cloudflare -Raw).Trim() }
npx --yes wrangler@latest pages deploy app --project-name cromapaint --branch main --commit-dirty=true
if ($LASTEXITCODE) { throw 'Cloudflare no aceptó la publicación' }
