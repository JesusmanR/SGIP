# Genera la narración del video: un .wav por frase con la voz colombiana «es-CO-GonzaloNeural» de Microsoft.
#
# Usa el paquete edge-tts (pip install edge-tts), que envía el texto de cada frase al servicio de voz en línea de
# Microsoft: hace falta internet. Sin internet queda voz.ps1 (voz de Windows, sin conexión).
#
# Mismo contrato que voz.ps1: lee escenas.json (UTF-8); cada frase se dice con su campo «voz» si lo tiene y si no
# con «texto» pasado por los reemplazos de «pronunciacion». Una frase cuyo texto no cambió no se vuelve a pedir:
# junto a cada .wav queda un .txt con la voz, la velocidad y lo que se dijo.
#
# Uso: python voz.py --escenas escenas.json --salida <carpeta> [--voz es-CO-GonzaloNeural] [--velocidad=-5%]  (con signo menos, pegado con «=»)
# ffmpeg convierte el mp3 recibido a .wav: FFMPEG_BIN = carpeta bin de ffmpeg; sin ella se usa ffmpeg del PATH.
import argparse
import asyncio
import json
import os
import re
import subprocess
import sys
import tempfile

try:
    import edge_tts
except ImportError:
    sys.exit('Falta el paquete edge-tts: pip install edge-tts')

parser = argparse.ArgumentParser(description='Narración del video con una voz en línea de Microsoft.')
parser.add_argument('--escenas', required=True)
parser.add_argument('--salida', required=True)
parser.add_argument('--voz', default='es-CO-GonzaloNeural')
parser.add_argument('--velocidad', default='+0%', help='p. ej. --velocidad=-5%% o --velocidad=+10%%')
args = parser.parse_args()

BIN = os.environ.get('FFMPEG_BIN')
FFMPEG = os.path.join(BIN, 'ffmpeg.exe') if BIN else 'ffmpeg'
INTENTOS = 4

with open(args.escenas, encoding='utf-8') as f:
    guion = json.load(f)
os.makedirs(args.salida, exist_ok=True)

# Reemplazos de pronunciación: palabra completa, distinguiendo mayúsculas, la clave más larga primero
# (así «INICIAR-SGIP» gana a «SGIP»). Igual que en voz.ps1.
reemplazos = sorted((guion.get('pronunciacion') or {}).items(), key=lambda kv: len(kv[0]), reverse=True)


def pronunciar(texto):
    for clave, valor in reemplazos:
        patron = r'(?<![\w-])' + re.escape(clave) + r'(?![\w-])'
        texto = re.sub(patron, lambda _m, v=valor: v, texto)
    return texto


async def decir(texto, wav):
    """Pide la frase al servicio (con reintentos: es una conexión de red) y la deja como .wav 22 050 Hz mono."""
    with tempfile.TemporaryDirectory() as tmp:
        mp3 = os.path.join(tmp, 'frase.mp3')
        for intento in range(1, INTENTOS + 1):
            try:
                await edge_tts.Communicate(texto, args.voz, rate=args.velocidad).save(mp3)
                break
            except Exception as error:  # noqa: BLE001 - cualquier fallo de red se reintenta igual
                if intento == INTENTOS:
                    raise
                print(f'  reintento {intento} ({error})', file=sys.stderr)
                await asyncio.sleep(2 * intento)
        # 22 050 Hz, 16 bits, mono, como voz.ps1: el armado lo convierte a AAC 48 kHz.
        subprocess.run([FFMPEG, '-v', 'error', '-y', '-i', mp3, '-ar', '22050', '-ac', '1', '-c:a', 'pcm_s16le', wav],
                       check=True)


async def main():
    hechas = iguales = 0
    for escena in guion['escenas']:
        for n, frase in enumerate(escena['frases'], start=1):
            ident = f"{escena['id']}-{n:02d}"
            dicho = frase.get('voz') or pronunciar(frase['texto'])
            wav = os.path.join(args.salida, f'{ident}.wav')
            txt = os.path.join(args.salida, f'{ident}.txt')
            clave = f'{args.voz}|{args.velocidad}|{dicho}'
            if os.path.exists(wav) and os.path.exists(txt):
                with open(txt, encoding='utf-8') as f:
                    if f.read() == clave:
                        iguales += 1
                        continue
            await decir(dicho, wav)
            with open(txt, 'w', encoding='utf-8', newline='') as f:
                f.write(clave)
            hechas += 1
    print(f'Voz {args.voz}: {hechas} frases generadas, {iguales} sin cambios, en {args.salida}')


asyncio.run(main())
