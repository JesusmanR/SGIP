# Video explicativo de SGIP

El video (9:40, 1280×720, H.264 + AAC, voz Microsoft Helena y subtítulos en español) se entrega aparte como `SGIP-video-explicativo.mp4`; aquí quedan su [guion](guion.md), sus subtítulos ([`SGIP-video-explicativo.srt`](SGIP-video-explicativo.srt)) y las [herramientas](herramientas/) para regenerarlo. Todo sale de `herramientas/escenas.json`. Hace falta Windows (voz SAPI), Node, ffmpeg (`FFMPEG_BIN` = la carpeta `bin` de ffmpeg; sin ella se usan `ffmpeg` y `ffprobe` del PATH) y el Playwright de `web/node_modules` (o `SGIP_NODE_MODULES`). `<trabajo>` es una carpeta temporal cualquiera.

1. Voz: `powershell -NoProfile -ExecutionPolicy Bypass -File herramientas/voz.ps1 -Escenas herramientas/escenas.json -Salida <trabajo>/voz`
2. Láminas (`herramientas/datos/` guarda la carpeta descomprimida y la salida real de `INICIAR-SGIP.cmd` del zip del 10 de diciembre): `node herramientas/laminas.mjs --salida <trabajo>/laminas --datos herramientas/datos [--raiz <árbol del zip>]`
3. Tiempos: `node herramientas/armar.mjs medir --trabajo <trabajo>`
4. (Opcional) Grabación en vivo, con SGIP encendido por `INICIAR-SGIP.cmd`: `node herramientas/grabar.mjs --trabajo <trabajo> --leeme <zip>/LEEME-INSTRUCTOR.md`. Sin ella se usan las capturas del manual. **Cambia datos** (abre turno, crea una venta, una cotización y una devolución, sube imágenes): hazlo solo sobre una copia descomprimida desechable del zip y, al terminar, `DETENER-SGIP.cmd` y borra esa carpeta.
5. Armado: `node herramientas/armar.mjs armar --trabajo <trabajo> --salida <ruta>/SGIP-video-explicativo.mp4 [--raiz <árbol del zip>]` (deja el `.srt` al lado).
6. Guion: `node herramientas/guion.mjs --tiempos <trabajo>/tiempos.json` reescribe `guion.md`.
