# Genera la narración del video: un .wav por frase con la voz «Microsoft Helena Desktop» (es-ES) de Windows.
#
# Lee escenas.json (UTF-8). Cada frase se dice con su campo «voz» si lo tiene (la versión escrita para que la voz
# pronuncie bien, p. ej. «ese ge i pe») y si no con «texto» (lo que sale en el subtítulo).
# Una frase cuyo texto no cambió no se vuelve a generar: junto a cada .wav queda un .txt con lo que se dijo.
#
# Uso: powershell -NoProfile -ExecutionPolicy Bypass -File voz.ps1 -Escenas escenas.json -Salida <carpeta>
param(
    [Parameter(Mandatory = $true)][string]$Escenas,
    [Parameter(Mandatory = $true)][string]$Salida,
    [int]$Velocidad = 0
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Speech

# Get-Content sin BOM lee en ANSI y rompe las tildes: se lee como UTF-8 explícito.
$json = [IO.File]::ReadAllText((Resolve-Path $Escenas), [Text.Encoding]::UTF8) | ConvertFrom-Json
New-Item -ItemType Directory -Force $Salida | Out-Null

$voz = New-Object System.Speech.Synthesis.SpeechSynthesizer
$voz.SelectVoice('Microsoft Helena Desktop')
$voz.Rate = $Velocidad
# 22 050 Hz, 16 bits, mono: el armado lo convierte a AAC 48 kHz.
$formato = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(22050, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
$utf8 = New-Object System.Text.UTF8Encoding($false)

# Reemplazos de pronunciación: palabra completa, distinguiendo mayúsculas, la clave más larga primero
# (así «INICIAR-SGIP» gana a «SGIP»).
$reemplazos = @()
if ($json.pronunciacion) {
    $reemplazos = $json.pronunciacion.PSObject.Properties | Sort-Object { $_.Name.Length } -Descending
}
function Pronunciar([string]$Texto) {
    foreach ($r in $reemplazos) {
        $patron = '(?<![\w-])' + [regex]::Escape($r.Name) + '(?![\w-])'
        $Texto = [regex]::Replace($Texto, $patron, [string]$r.Value)
    }
    return $Texto
}

$hechas = 0; $iguales = 0
foreach ($escena in $json.escenas) {
    $n = 0
    foreach ($frase in $escena.frases) {
        $n++
        $id = '{0}-{1:D2}' -f $escena.id, $n
        $dicho = if ($frase.voz) { [string]$frase.voz } else { Pronunciar ([string]$frase.texto) }
        $wav = Join-Path $Salida "$id.wav"
        $txt = Join-Path $Salida "$id.txt"
        $clave = "$Velocidad|$dicho"
        if ((Test-Path $wav) -and (Test-Path $txt) -and ([IO.File]::ReadAllText($txt, $utf8) -eq $clave)) { $iguales++; continue }
        $voz.SetOutputToWaveFile($wav, $formato)
        $voz.Speak($dicho)
        $voz.SetOutputToNull()
        [IO.File]::WriteAllText($txt, $clave, $utf8)
        $hechas++
    }
}
$voz.Dispose()
Write-Host "Voz: $hechas frases generadas, $iguales sin cambios, en $Salida"
