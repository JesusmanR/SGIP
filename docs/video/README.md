# Video explicativo de SGIP

El video (≈ 9,5 min, 1280×720, H.264 + AAC, voz Microsoft Helena y subtítulos en español) se entrega aparte como `SGIP-video-explicativo.mp4`; aquí quedan su [guion](guion.md), sus subtítulos ([`SGIP-video-explicativo.srt`](SGIP-video-explicativo.srt)) y las [herramientas](herramientas/) para regenerarlo. Todo sale de `herramientas/escenas.json`. Hace falta Windows (voz SAPI), Node, ffmpeg (`FFMPEG_BIN`, por defecto `C:/dev/herramientas/ffmpeg/.../bin`) y el Playwright de `web/node_modules` (o `SGIP_NODE_MODULES`). `<trabajo>` es una carpeta temporal cualquiera.

1. Voz: `powershell -File herramientas/voz.ps1 -Escenas herramientas/escenas.json -Salida <trabajo>/voz`
2. Láminas: `node herramientas/laminas.mjs --salida <trabajo>/laminas --datos <carpeta con carpeta.txt y consola.txt> [--raiz <árbol del zip>]`
3. Tiempos: `node herramientas/armar.mjs medir --trabajo <trabajo>`
4. (Opcional) Grabación en vivo, con SGIP encendido por `INICIAR-SGIP.cmd`: `node herramientas/grabar.mjs --trabajo <trabajo> --leeme <zip>/LEEME-INSTRUCTOR.md`. Sin ella se usan las capturas del manual.
5. Armado: `node herramientas/armar.mjs armar --trabajo <trabajo> --salida <ruta>/SGIP-video-explicativo.mp4 [--raiz <árbol del zip>]` (deja el `.srt` al lado).
6. Guion: `node herramientas/guion.mjs --tiempos <trabajo>/tiempos.json` reescribe `guion.md`.
