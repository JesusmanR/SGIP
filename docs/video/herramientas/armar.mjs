// Arma el video con ffmpeg a partir de escenas.json, la voz (voz.py o voz.ps1), las láminas (laminas.mjs) y, si existen,
// las grabaciones de la Fase B (grabar.mjs).
//
// Uso:
//   node armar.mjs medir --trabajo <carpeta>            solo mide la voz y escribe <trabajo>/tiempos.json
//   node armar.mjs armar --trabajo <carpeta> --salida <archivo.mp4> [--raiz <árbol de SGIP>] [--hasta <id>]
//
// <trabajo> contiene voz/ (un .wav por frase), laminas/ (un .png por lámina) y, opcional, grabaciones/
// (<toma>.webm y <toma>.json con { "inicios": { <escena>: segundo de la grabación donde empieza } }).
// Sale: el .mp4 (H.264 + AAC + subtítulos mov_text en español) y el .srt al lado, con el mismo nombre.
//
// Sincronía: cada escena dura lo que su narración más un respiro. Una imagen fija dura eso; una grabación más
// corta congela su último cuadro (tpad) y una más larga hace esperar a la voz (silencio al final de la escena).
// El audio se arma entero en PCM y se codifica una sola vez, para que no se acumule desfase entre escenas.
import { spawnSync } from 'node:child_process'
import { readFileSync, writeFileSync, mkdirSync, existsSync, copyFileSync } from 'node:fs'
import { join, dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const AQUI = dirname(fileURLToPath(import.meta.url))
const [orden, ...resto] = process.argv.slice(2)
const args = Object.fromEntries(resto.reduce((acc, v, i, a) => (v.startsWith('--') ? [...acc, [v.slice(2), a[i + 1]?.startsWith('--') || a[i + 1] === undefined ? true : a[i + 1]]] : acc), []))
const REPO = resolve(AQUI, '..', '..', '..')
const RAIZ = resolve(args.raiz ?? REPO)
const TRABAJO = resolve(args.trabajo ?? fail('Falta --trabajo'))
// FFMPEG_BIN = carpeta bin de ffmpeg; sin ella se usan ffmpeg y ffprobe del PATH.
const BIN = process.env.FFMPEG_BIN
const FFMPEG = BIN ? join(BIN, 'ffmpeg.exe') : 'ffmpeg'
const FFPROBE = BIN ? join(BIN, 'ffprobe.exe') : 'ffprobe'
const ANCHO = 1280, ALTO = 720, CPS = 30, HZ = 48000
const INICIO = 0.4, ENTRE = 0.35, FINAL = 0.7   // segundos de silencio: antes, entre y después de las frases
function fail(m) { console.error(m); process.exit(2) }

const guion = JSON.parse(readFileSync(join(AQUI, 'escenas.json'), 'utf8'))

function ejecutar(programa, argumentos) {
  const r = spawnSync(programa, argumentos, { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 })
  if (r.status !== 0) fail(`${programa} falló:\n${argumentos.join(' ')}\n${(r.stderr || '').split('\n').slice(-15).join('\n')}`)
  return r.stdout
}
const duracion = (archivo) => Number(ejecutar(FFPROBE, ['-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', archivo]).trim())
const cuadros = (s) => Math.ceil(s * CPS - 1e-6) / CPS   // redondea hacia arriba a un cuadro entero
const fijo = (s) => s.toFixed(3)

// --- Medir: cuándo empieza cada frase dentro de su escena y cuánto dura la escena ---
function medir() {
  const tiempos = guion.escenas.map((e) => {
    let t = INICIO
    const frases = e.frases.map((f, k) => {
      const wav = join(TRABAJO, 'voz', `${e.id}-${String(k + 1).padStart(2, '0')}.wav`)
      if (!existsSync(wav)) fail(`Falta la voz ${wav}: ejecuta voz.py (o voz.ps1)`)
      const d = duracion(wav)
      const frase = { wav, inicio: t, duracion: d }
      t += d + ENTRE
      return frase
    })
    const voz = t - ENTRE + FINAL
    return { id: e.id, frases, voz: cuadros(voz) }
  })
  writeFileSync(join(TRABAJO, 'tiempos.json'), JSON.stringify(tiempos, null, 2))
  return tiempos
}

// --- Subtítulos: frases largas se parten en trozos de hasta dos líneas, con tiempo proporcional al largo ---
function partir(texto, maximo = 84) {
  texto = texto.trim()
  if (texto.length <= maximo) return [texto]
  // Se parte cerca de la mitad, prefiriendo un signo de puntuación y luego un «y», «que» u «o».
  let mejor = null
  for (let i = 1; i < texto.length - 1; i++) {
    if (texto[i] !== ' ') continue
    const peso = /[.:;,]$/.test(texto.slice(0, i)) ? 0 : /^ (y|que|o|para|con|sin|y,) /.test(texto.slice(i)) ? 1 : 2
    const nota = Math.abs(i - texto.length / 2) / texto.length + peso * 0.12
    if (!mejor || nota < mejor.nota) mejor = { i, nota }
  }
  return [...partir(texto.slice(0, mejor.i), maximo), ...partir(texto.slice(mejor.i + 1), maximo)]
}
function dosLineas(texto, ancho = 46) {
  if (texto.length <= ancho) return texto
  const mitad = texto.length / 2
  let mejor = -1
  for (let i = 0; i < texto.length; i++) if (texto[i] === ' ' && (mejor < 0 || Math.abs(i - mitad) < Math.abs(mejor - mitad))) mejor = i
  return mejor < 0 ? texto : texto.slice(0, mejor) + '\n' + texto.slice(mejor + 1)
}
const reloj = (s) => {
  const ms = Math.round(s * 1000)
  const p = (n, w = 2) => String(n).padStart(w, '0')
  return `${p(Math.floor(ms / 3600000))}:${p(Math.floor(ms / 60000) % 60)}:${p(Math.floor(ms / 1000) % 60)},${p(ms % 1000, 3)}`
}

// --- Visual de cada escena (solo video, sin audio) ---
const desdeRaiz = (ruta) => (existsSync(join(RAIZ, ruta)) ? join(RAIZ, ruta) : join(REPO, ruta))
const ESCALA = `scale=${ANCHO}:${ALTO}:force_original_aspect_ratio=decrease:flags=lanczos,pad=${ANCHO}:${ALTO}:(ow-iw)/2:(oh-ih)/2:color=F7F7F9,setsar=1,fps=${CPS},format=yuv420p`
const H264 = ['-c:v', 'libx264', '-preset', 'medium', '-crf', '18', '-pix_fmt', 'yuv420p', '-r', String(CPS), '-video_track_timescale', '15360', '-an']

function visual(e, t, destino) {
  const toma = e.visual.toma && join(TRABAJO, 'grabaciones', `${e.visual.toma}.webm`)
  if (toma && existsSync(toma)) {
    // <toma>.json trae { inicios: { <escena>: segundo } }: una grabación puede cubrir varias escenas seguidas
    // (la caja y su recibo); cada escena usa su tramo, hasta donde empieza la siguiente.
    const meta = JSON.parse(readFileSync(toma.replace(/\.webm$/, '.json'), 'utf8'))
    const inicio = meta.inicios[e.id] ?? fail(`${toma}: no trae el inicio de ${e.id}`)
    const despues = Object.values(meta.inicios).filter((s) => s > inicio)
    const util = (despues.length ? Math.min(...despues) : duracion(toma)) - inicio
    const largo = Math.max(t.voz, cuadros(util))
    ejecutar(FFMPEG, ['-y', '-v', 'error', '-ss', fijo(inicio), '-t', fijo(util), '-i', toma,
      '-vf', `${ESCALA},tpad=stop_mode=clone:stop_duration=${fijo(Math.max(0, largo - util) + 1)}`,
      '-t', fijo(largo), ...H264, destino])
    return { largo, fuente: `grabación ${e.visual.toma}` }
  }
  if (e.visual.tipo === 'lamina') {
    const png = join(TRABAJO, 'laminas', `${e.id}.png`)
    if (!existsSync(png)) fail(`Falta la lámina ${png}: ejecuta laminas.mjs`)
    ejecutar(FFMPEG, ['-y', '-v', 'error', '-loop', '1', '-framerate', String(CPS), '-i', png, '-vf', ESCALA, '-t', fijo(t.voz), ...H264, destino])
    return { largo: t.voz, fuente: 'lámina' }
  }
  // Capturas: cada una se ve desde la frase que la nombra hasta la siguiente que nombra otra.
  const cambios = []
  e.frases.forEach((f, k) => { if (f.pantalla) cambios.push({ img: desdeRaiz(f.pantalla), desde: k === 0 ? 0 : t.frases[k].inicio - ENTRE / 2 }) })
  if (!cambios.length || cambios[0].desde !== 0) fail(`${e.id}: la primera frase debe nombrar su pantalla`)
  const entradas = [], filtros = []
  cambios.forEach((c, i) => {
    const hasta = i + 1 < cambios.length ? cambios[i + 1].desde : t.voz
    const largo = cuadros(hasta) - cuadros(c.desde)
    entradas.push('-loop', '1', '-framerate', String(CPS), '-t', fijo(largo), '-i', c.img)
    filtros.push(`[${i}:v]${ESCALA},trim=duration=${fijo(largo)}[v${i}]`)
  })
  const filtro = `${filtros.join(';')};${cambios.map((_, i) => `[v${i}]`).join('')}concat=n=${cambios.length}:v=1:a=0[v]`
  ejecutar(FFMPEG, ['-y', '-v', 'error', ...entradas, '-filter_complex', filtro, '-map', '[v]', '-t', fijo(t.voz), ...H264, destino])
  return { largo: t.voz, fuente: `${cambios.length} capturas` }
}

// --- Audio de cada escena: silencio, frases y silencios, hasta el largo exacto de su visual ---
function audio(t, largo, destino) {
  const entradas = []
  const silencio = (s) => entradas.push('-f', 'lavfi', '-t', fijo(s), '-i', `anullsrc=r=${HZ}:cl=mono`)
  silencio(INICIO)
  t.frases.forEach((f, k) => { if (k > 0) silencio(ENTRE); entradas.push('-i', f.wav) })
  const n = entradas.filter((x) => x === '-i').length
  const cada = Array.from({ length: n }, (_, i) => `[${i}:a]aresample=${HZ},aformat=sample_fmts=s16:channel_layouts=mono[s${i}]`)
  const filtro = `${cada.join(';')};${cada.map((_, i) => `[s${i}]`).join('')}concat=n=${n}:v=0:a=1,apad=whole_dur=${fijo(largo)},atrim=duration=${fijo(largo)}[a]`
  ejecutar(FFMPEG, ['-y', '-v', 'error', ...entradas, '-filter_complex', filtro, '-map', '[a]', '-c:a', 'pcm_s16le', '-ar', String(HZ), '-ac', '1', destino])
}

function armar() {
  const salida = resolve(args.salida ?? fail('Falta --salida'))
  const tiempos = medir()
  const dir = join(TRABAJO, 'escenas')
  mkdirSync(dir, { recursive: true })
  mkdirSync(dirname(salida), { recursive: true })
  const lista = [], audios = [], cues = []
  let reloj0 = 0, vozTotal = 0
  for (const e of guion.escenas) {
    const t = tiempos.find((x) => x.id === e.id)
    const mp4 = join(dir, `${e.id}.mp4`), wav = join(dir, `${e.id}.wav`)
    // --solo-srt: ensayo rápido de los subtítulos sin codificar nada (cada escena dura lo que su voz).
    const v = args['solo-srt'] ? { fuente: 'sin codificar' } : visual(e, t, mp4)
    const largo = args['solo-srt'] ? t.voz : duracion(mp4)   // lo que de verdad dura el clip, para no acumular desfase
    if (!args['solo-srt']) audio(t, largo, wav)
    e.frases.forEach((f, k) => {
      const fr = t.frases[k]
      vozTotal += fr.duracion
      const trozos = partir(f.texto)
      const total = trozos.reduce((s, x) => s + x.length, 0)
      let ini = reloj0 + fr.inicio
      trozos.forEach((x) => {
        const d = fr.duracion * x.length / total
        cues.push({ ini, fin: ini + d, texto: dosLineas(x) })
        ini += d
      })
    })
    console.log(`${e.id.padEnd(24)} ${largo.toFixed(2).padStart(6)} s  ${v.fuente}`)
    lista.push(`file '${mp4.replace(/\\/g, '/')}'`)
    audios.push(`file '${wav.replace(/\\/g, '/')}'`)
    reloj0 += largo
    if (args.hasta === e.id) break
  }
  writeFileSync(join(dir, 'video.txt'), lista.join('\n'))
  writeFileSync(join(dir, 'audio.txt'), audios.join('\n'))
  const srt = cues.map((c, i) => `${i + 1}\n${reloj(c.ini)} --> ${reloj(Math.min(c.fin + 0.25, cues[i + 1]?.ini ?? Infinity))}\n${c.texto}\n`).join('\n')
  const srtSalida = salida.replace(/\.mp4$/i, '.srt')
  writeFileSync(srtSalida, srt)
  if (args['solo-srt']) { console.log(`\nVoz: ${vozTotal.toFixed(1)} s · escenas: ${reloj0.toFixed(1)} s · ${cues.length} subtítulos · ${srtSalida}`); return }
  const video = join(dir, 'video.mp4'), voz = join(dir, 'voz.wav')
  ejecutar(FFMPEG, ['-y', '-v', 'error', '-f', 'concat', '-safe', '0', '-i', join(dir, 'video.txt'), '-c', 'copy', video])
  ejecutar(FFMPEG, ['-y', '-v', 'error', '-f', 'concat', '-safe', '0', '-i', join(dir, 'audio.txt'), '-c', 'copy', voz])
  ejecutar(FFMPEG, ['-y', '-v', 'error', '-i', video, '-i', voz, '-i', srtSalida,
    '-map', '0:v', '-map', '1:a', '-map', '2:s', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '160k', '-ar', String(HZ), '-ac', '2',
    '-c:s', 'mov_text', '-metadata:s:a:0', 'language=spa', '-metadata:s:s:0', 'language=spa', '-metadata:s:s:0', 'title=Español',
    '-metadata', `title=${guion.titulo}`, '-movflags', '+faststart', '-shortest', salida])
  console.log(`\nVoz (suma de frases): ${vozTotal.toFixed(1)} s · video: ${duracion(salida).toFixed(1)} s · ${cues.length} subtítulos`)
  console.log(`Listo: ${salida}\n       ${srtSalida}`)
}

if (orden === 'medir') { const t = medir(); console.log(`tiempos.json: ${t.length} escenas, ${t.reduce((s, x) => s + x.voz, 0).toFixed(1)} s`) }
else if (orden === 'armar') armar()
else fail('Uso: node armar.mjs medir|armar --trabajo <carpeta> [--salida <mp4>] [--raiz <árbol>]')
