# Compila la VERSION DE PRUEBA de Sobremesa y la publica en GitHub Releases.
# Los celulares con la version de prueba instalada veran "Actualizar a la version X" al abrirla.
#
# Uso:  .\publicar.ps1 -Notas "Que cambio en esta version"
# Antes: subir versionCode y versionName en app\build.gradle.kts (las de prueba llevan 3 numeros: 0.2.1)
#
# Ojo: la version de prueba se firma con la llave de depuracion de ESTA computadora.
# Si se publica desde otra computadora, el celular no la dejara instalar encima.

param(
    [Parameter(Mandatory = $true)][string]$Notas
)
# 'Continue': en PowerShell 5 los avisos de gh/gradle por stderr no deben cortar el script;
# cada paso revisa $LASTEXITCODE y corta con throw si falla.
$ErrorActionPreference = 'Continue'
Set-Location $PSScriptRoot

$gradle = Get-Content app\build.gradle.kts -Raw
$version = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$repo = (Select-String -Path gradle.properties -Pattern '^actualizaciones\.repo=(.*)$').Matches[0].Groups[1].Value.Trim()
if (-not $repo) { throw 'Falta actualizaciones.repo en gradle.properties' }

$gh = Get-Command gh -ErrorAction SilentlyContinue
$gh = if ($gh) { $gh.Source } else { "$env:LOCALAPPDATA\Programs\gh\bin\gh.exe" }

& $gh release view "v$version" -R $repo *> $null
if ($LASTEXITCODE -eq 0) { throw "La version v$version ya esta publicada. Sube versionName/versionCode en app\build.gradle.kts." }

# Cada APK publicado debe salir de un commit guardado, para poder volver a ese codigo.
$pendientes = git status --porcelain
if ($pendientes) { throw "Hay cambios sin commit. Haz commit antes de publicar:`n$($pendientes -join "`n")" }
git rev-parse -q --verify "refs/tags/v$version" *> $null
if ($LASTEXITCODE -eq 0) { throw "Ya existe la etiqueta v$version en git. Sube versionName/versionCode." }

# Sin local.properties: la ruta del SDK va por variable de entorno
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }

Write-Host "Compilando $version (prueba)..." -ForegroundColor Cyan
& .\gradlew.bat assemblePrueba --console=plain -q
if ($LASTEXITCODE -ne 0) { throw 'Fallo la compilacion' }

New-Item -ItemType Directory -Force APK | Out-Null
$apk = "APK\Sobremesa-$version.apk"
Copy-Item app\build\outputs\apk\prueba\app-prueba.apk $apk -Force

Write-Host "Publicando v$version en $repo..." -ForegroundColor Cyan
$notasArchivo = Join-Path $env:TEMP "sobremesa-notas.md"
[IO.File]::WriteAllText($notasArchivo, $Notas, (New-Object Text.UTF8Encoding $false))
& $gh release create "v$version" $apk -R $repo --title "Sobremesa $version (prueba)" --notes-file $notasArchivo
if ($LASTEXITCODE -ne 0) { throw 'Fallo la publicacion' }

# Marca en git el codigo exacto de esta version y lo sube.
git tag -a "v$version" -m "Sobremesa $version"
git push -q origin main "v$version"
if ($LASTEXITCODE -ne 0) { Write-Host "Ojo: la version se publico pero no se pudo subir la etiqueta a git." -ForegroundColor Yellow }
Write-Host "Listo: v$version publicada. Abre Sobremesa en el celular para actualizar." -ForegroundColor Green
