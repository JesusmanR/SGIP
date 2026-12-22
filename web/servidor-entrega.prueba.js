// @vitest-environment node
//
// Pruebas del servidor del front del paquete de entrega (servidor-entrega.mjs): sirve web/dist y
// reenvía /api al back, sin dependencias. Cada prueba levanta servidores de verdad en puertos libres
// de 127.0.0.1 (el puerto 0 lo elige el sistema), nunca en 5173 ni 8080.
import http from 'node:http'
import net from 'node:net'
import { createHash, randomBytes } from 'node:crypto'
import { existsSync, mkdtempSync, mkdirSync, readFileSync, writeFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import fs from 'node:fs'
import { afterAll, beforeAll, describe, expect, it, vi } from 'vitest'
import { iniciarServidorEntrega } from './servidor-entrega.mjs'

const INDEX = '<!doctype html><html><body>SGIP índice</body></html>'
const SECRETO = 'esto no debe salir'
// Un «video» de 1000 bytes distintos entre sí: así cada trozo pedido por partes se puede comparar.
const VIDEO = Buffer.from(Array.from({ length: 1000 }, (_, i) => i % 251))
// Un archivo real de Windows fuera de dist: si alguna ruta lo devolviera, la guarda no sirve.
const WIN_INI = existsSync('C:/Windows/win.ini') ? readFileSync('C:/Windows/win.ini', 'utf8') : null

let raiz
let dist
let back
let front
let ultimaPeticion

/** Pide una ruta al front tal cual (sin normalizar los «..», como haría un atacante). */
function pedir(ruta, { metodo = 'GET', cabeceras = {}, cuerpo } = {}) {
  return new Promise((resolver, rechazar) => {
    const peticion = http.request({
      host: '127.0.0.1', port: front.address().port, path: ruta, method: metodo, headers: cabeceras,
    }, (respuesta) => {
      const trozos = []
      respuesta.on('data', (t) => trozos.push(t))
      respuesta.on('end', () => resolver({ estado: respuesta.statusCode, cabeceras: respuesta.headers, cuerpo: Buffer.concat(trozos) }))
    })
    peticion.on('error', rechazar)
    if (cuerpo) peticion.write(cuerpo)
    peticion.end()
  })
}

function escuchar(servidor) {
  return new Promise((resolver) => servidor.listen(0, '127.0.0.1', resolver))
}

beforeAll(async () => {
  // Un dist de mentira y, al lado (fuera de dist), un archivo que nadie debe poder leer.
  raiz = mkdtempSync(join(tmpdir(), 'sgip-servidor-'))
  dist = join(raiz, 'dist')
  mkdirSync(join(dist, 'assets'), { recursive: true })
  writeFileSync(join(dist, 'index.html'), INDEX)
  writeFileSync(join(dist, 'assets', 'app-123.js'), 'console.log("hola")')
  writeFileSync(join(dist, 'assets', 'estilos-9.css'), 'body{}')
  writeFileSync(join(raiz, 'secreto.txt'), SECRETO)
  // Lo que Vite copia de public/ a dist/: la captura de la landing y el video con sus subtítulos.
  mkdirSync(join(dist, 'landing'))
  mkdirSync(join(dist, 'media'))
  writeFileSync(join(dist, 'landing', 'panel-claro.png'), Buffer.from([0x89, 0x50, 0x4e, 0x47]))
  writeFileSync(join(dist, 'media', 'sgip-demo.mp4'), VIDEO)
  writeFileSync(join(dist, 'media', 'sgip-demo.vtt'), 'WEBVTT\n')
  // Lo de la web instalable, también copiado de public/ a la raíz de dist.
  writeFileSync(join(dist, 'manifest.webmanifest'), '{"name":"SGIP"}')
  writeFileSync(join(dist, 'sw.js'), 'self.addEventListener("fetch", () => {})')

  // Un back de mentira: guarda lo que recibe y responde según la ruta.
  back = http.createServer((peticion, respuesta) => {
    const trozos = []
    peticion.on('data', (t) => trozos.push(t))
    peticion.on('end', () => {
      const cuerpo = Buffer.concat(trozos)
      ultimaPeticion = { metodo: peticion.method, url: peticion.url, cabeceras: peticion.headers, cuerpo }
      if (peticion.url.startsWith('/api/v1/descarga')) {
        const bytes = Buffer.from(Array.from({ length: 256 }, (_, i) => i))
        respuesta.writeHead(200, {
          'Content-Type': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
          'Content-Disposition': 'attachment; filename="informe.xlsx"',
        })
        respuesta.end(bytes)
        return
      }
      if (peticion.url.startsWith('/api/v1/eco-binario')) {
        respuesta.writeHead(200, { 'Content-Type': 'text/plain' })
        respuesta.end(createHash('sha256').update(cuerpo).digest('hex'))
        return
      }
      if (peticion.url.startsWith('/api/v1/auth/login')) {
        respuesta.writeHead(200, {
          'Content-Type': 'application/json',
          'Set-Cookie': 'sgip_sesion=abc; HttpOnly; SameSite=Strict; Path=/api',
        })
        respuesta.end('{}')
        return
      }
      if (peticion.url.startsWith('/api/v1/dos-cookies')) {
        respuesta.writeHead(200, { 'Set-Cookie': ['a=1; Path=/api', 'b=2; HttpOnly; Path=/api'] })
        respuesta.end()
        return
      }
      respuesta.writeHead(201, { 'Content-Type': 'application/json', 'X-Del-Back': 'si' })
      respuesta.end(JSON.stringify({ recibido: cuerpo.toString('utf8') }))
    })
  })
  await escuchar(back)

  front = await iniciarServidorEntrega({ dist, api: `http://127.0.0.1:${back.address().port}`, puerto: 0 })
})

afterAll(async () => {
  await new Promise((r) => front.close(r))
  await new Promise((r) => back.close(r))
  rmSync(raiz, { recursive: true, force: true })
})

describe('servidor-entrega: archivos de la pantalla', () => {
  it('escucha solo en 127.0.0.1', () => {
    expect(front.address().address).toBe('127.0.0.1')
  })

  it('sirve index.html en la raíz como HTML', async () => {
    const r = await pedir('/')
    expect(r.estado).toBe(200)
    expect(r.cabeceras['content-type']).toMatch(/^text\/html/)
    expect(r.cuerpo.toString('utf8')).toBe(INDEX)
  })

  it('sirve los recursos de dist/assets con su tipo', async () => {
    const js = await pedir('/assets/app-123.js')
    expect(js.estado).toBe(200)
    expect(js.cabeceras['content-type']).toMatch(/^text\/javascript/)
    const css = await pedir('/assets/estilos-9.css')
    expect(css.estado).toBe(200)
    expect(css.cabeceras['content-type']).toMatch(/^text\/css/)
  })

  it('responde index.html a una ruta de la pantalla (SPA) sin extensión', async () => {
    const r = await pedir('/caja/turnos?x=1')
    expect(r.estado).toBe(200)
    expect(r.cuerpo.toString('utf8')).toBe(INDEX)
  })

  it('un recurso con extensión que no existe es 404, no index.html', async () => {
    const r = await pedir('/assets/no-existe.js')
    expect(r.estado).toBe(404)
  })

  it('sirve la captura de la landing como image/png', async () => {
    const r = await pedir('/landing/panel-claro.png')
    expect(r.estado).toBe(200)
    expect(r.cabeceras['content-type']).toBe('image/png')
  })

  it('sirve el video como video/mp4 y sus subtítulos como text/vtt', async () => {
    const video = await pedir('/media/sgip-demo.mp4')
    expect(video.estado).toBe(200)
    expect(video.cabeceras['content-type']).toBe('video/mp4')
    const subtitulos = await pedir('/media/sgip-demo.vtt')
    expect(subtitulos.estado).toBe(200)
    expect(subtitulos.cabeceras['content-type']).toMatch(/^text\/vtt/)
  })

  it('un video que no existe es 404, no index.html', async () => {
    const r = await pedir('/media/no-existe.mp4')
    expect(r.estado).toBe(404)
    expect(r.cuerpo.toString('utf8')).not.toBe(INDEX)
  })

  // Solo /assets lleva huella en el nombre. El video y las capturas se reemplazan con el mismo nombre:
  // guardados como inmutables, quien abrió la landing antes no vería nunca la versión nueva.
  it('solo /assets se guarda como inmutable; lo copiado de public/ se revalida', async () => {
    expect((await pedir('/assets/app-123.js')).cabeceras['cache-control']).toMatch(/immutable/)
    for (const ruta of ['/landing/panel-claro.png', '/media/sgip-demo.mp4']) {
      const control = (await pedir(ruta)).cabeceras['cache-control']
      expect(control, ruta).not.toMatch(/immutable/)
      expect(control, ruta).toMatch(/no-cache/)
    }
  })

  // Un manifiesto o un service worker guardados como inmutables dejarían la app instalada con la versión vieja.
  it('sirve el manifiesto como application/manifest+json sin caché larga', async () => {
    const r = await pedir('/manifest.webmanifest')
    expect(r.estado).toBe(200)
    expect(r.cabeceras['content-type']).toBe('application/manifest+json')
    expect(r.cabeceras['cache-control']).toBe('no-cache')
  })

  it('sirve un archivo .js de la raíz con no-cache', async () => {
    const r = await pedir('/sw.js')
    expect(r.estado).toBe(200)
    expect(r.cabeceras['content-type']).toMatch(/^text\/javascript/)
    expect(r.cabeceras['cache-control']).toBe('no-cache')
  })

  it.each(['/../secreto.txt', '/%2e%2e/secreto.txt', '/assets/..%2f..%2fsecreto.txt', '/..%5csecreto.txt'])(
    'no deja salir de dist: %s', async (ruta) => {
      const r = await pedir(ruta)
      expect(r.cuerpo.toString('utf8')).not.toContain(SECRETO)
      expect([400, 403, 404]).toContain(r.estado)
    })
})

describe('servidor-entrega: video por partes y revalidación', () => {
  it('si el cliente corta la descarga (adelantar el video), el archivo se cierra', async () => {
    // Un archivo grande: el servidor no alcanza a mandarlo entero antes de que el cliente corte.
    writeFileSync(join(dist, 'media', 'grande.mp4'), Buffer.alloc(16 * 1024 * 1024, 7))
    const flujos = []
    const original = fs.createReadStream
    const espia = vi.spyOn(fs, 'createReadStream').mockImplementation((...a) => { const f = original(...a); flujos.push(f); return f })
    try {
      await new Promise((resolver, rechazar) => {
        const peticion = http.get({ host: '127.0.0.1', port: front.address().port, path: '/media/grande.mp4' }, (respuesta) => {
          respuesta.once('data', () => { peticion.destroy(); resolver() })
        })
        peticion.on('error', (e) => (e.code === 'ECONNRESET' ? resolver() : rechazar(e)))
      })
      expect(flujos).toHaveLength(1)
      await vi.waitFor(() => expect(flujos[0].destroyed).toBe(true), { timeout: 3000 })
      const r = await pedir('/media/sgip-demo.mp4')
      expect(r.estado).toBe(200)
    } finally {
      espia.mockRestore()
    }
  })

  it('anuncia que acepta partes y manda la fecha de modificación', async () => {
    const r = await pedir('/media/sgip-demo.mp4')
    expect(r.estado).toBe(200)
    expect(r.cabeceras['accept-ranges']).toBe('bytes')
    expect(r.cabeceras['last-modified']).toBeTruthy()
    expect(r.cuerpo.equals(VIDEO)).toBe(true)
  })

  it.each([
    ['bytes=0-99', 0, 99],
    ['bytes=900-', 900, 999],
    ['bytes=-50', 950, 999],
    ['bytes=990-5000', 990, 999],
  ])('%s responde 206 con ese trozo', async (rango, desde, hasta) => {
    const r = await pedir('/media/sgip-demo.mp4', { cabeceras: { Range: rango } })
    expect(r.estado).toBe(206)
    expect(r.cabeceras['content-range']).toBe(`bytes ${desde}-${hasta}/1000`)
    expect(r.cabeceras['content-length']).toBe(String(hasta - desde + 1))
    expect(r.cabeceras['content-type']).toBe('video/mp4')
    expect(r.cuerpo.length).toBe(hasta - desde + 1)
    expect(r.cuerpo.equals(VIDEO.subarray(desde, hasta + 1))).toBe(true)
  })

  it.each(['bytes=2000-3000', 'bytes=500-100', 'bytes=abc', 'bytes=-0', 'items=0-10'])(
    'un rango imposible o mal escrito (%s) responde 416 con el tamaño', async (rango) => {
      const r = await pedir('/media/sgip-demo.mp4', { cabeceras: { Range: rango } })
      expect(r.estado).toBe(416)
      expect(r.cabeceras['content-range']).toBe('bytes */1000')
    })

  it('con If-Modified-Since igual a la fecha del archivo responde 304 sin cuerpo', async () => {
    const primera = await pedir('/landing/panel-claro.png')
    const fecha = primera.cabeceras['last-modified']
    const r = await pedir('/landing/panel-claro.png', { cabeceras: { 'If-Modified-Since': fecha } })
    expect(r.estado).toBe(304)
    expect(r.cuerpo.length).toBe(0)
  })

  it('con una fecha anterior al archivo lo manda entero', async () => {
    const r = await pedir('/landing/panel-claro.png', { cabeceras: { 'If-Modified-Since': 'Mon, 01 Jan 2001 00:00:00 GMT' } })
    expect(r.estado).toBe(200)
    expect(r.cuerpo.length).toBe(4)
  })

  it.each(['/media/no-existe', '/media/', '/landing/nada', '/landing/sub/carpeta'])(
    '%s no es una ruta de la pantalla: 404, no index.html', async (ruta) => {
      const r = await pedir(ruta)
      expect(r.estado).toBe(404)
      expect(r.cuerpo.toString('utf8')).not.toBe(INDEX)
    })
})

describe('servidor-entrega: rutas tramposas', () => {
  it.each([
    '/C:/Windows/win.ini',
    '/%43:%5cWindows%5cwin.ini',
    '/%5c%5cservidor%5cx',
    '/index.html%00.js',
    '/%E0%A4%A',
  ])('responde 403 y no sirve nada de fuera: %s', async (ruta) => {
    const r = await pedir(ruta)
    expect(r.estado).toBe(403)
    if (WIN_INI) expect(r.cuerpo.toString('utf8')).not.toContain(WIN_INI.trim().slice(0, 20))
  })

  it('/apix no es la API: no va al back, es una ruta de la pantalla', async () => {
    ultimaPeticion = null
    const r = await pedir('/apix')
    expect(ultimaPeticion).toBeNull()
    expect(r.cuerpo.toString('utf8')).toBe(INDEX)
  })

  it('rechaza un Host ajeno (protección contra DNS rebinding), también en /api', async () => {
    ultimaPeticion = null
    const pagina = await pedir('/', { cabeceras: { Host: 'atacante.example:5173' } })
    expect(pagina.estado).toBe(403)
    const api = await pedir('/api/v1/productos', { cabeceras: { Host: 'atacante.example' } })
    expect(api.estado).toBe(403)
    expect(ultimaPeticion).toBeNull()
  })

  it('acepta localhost con el puerto propio', async () => {
    const r = await pedir('/', { cabeceras: { Host: `localhost:${front.address().port}` } })
    expect(r.estado).toBe(200)
  })

  it('una ruta de /api que no se puede reenviar responde 400 y el servidor sigue vivo', async () => {
    // Se escribe la petición a mano: un cliente normal no deja mandar una ruta con bytes fuera de ASCII.
    const respuesta = await new Promise((resolver, rechazar) => {
      const socket = net.connect(front.address().port, '127.0.0.1', () => {
        socket.write(Buffer.concat([
          Buffer.from('GET /api/v1/productos/'), Buffer.from([0xf1]),
          Buffer.from(` HTTP/1.1\r\nHost: 127.0.0.1:${front.address().port}\r\nConnection: close\r\n\r\n`),
        ]))
      })
      let datos = ''
      socket.on('data', (t) => { datos += t.toString('latin1') })
      socket.on('end', () => resolver(datos))
      socket.on('error', rechazar)
    })
    expect(respuesta).toMatch(/^HTTP\/1\.1 400/)
    const despues = await pedir('/')
    expect(despues.estado).toBe(200)
  })
})

describe('servidor-entrega: reenvío de /api al back', () => {
  it('conserva método, ruta, cabeceras, cuerpo y estado', async () => {
    const r = await pedir('/api/v1/productos?pagina=2', {
      metodo: 'PUT',
      cabeceras: { 'Content-Type': 'application/json', 'X-SGIP-Usuario': '7', Cookie: 'sgip_sesion=abc' },
      cuerpo: JSON.stringify({ nombre: 'Tornillo ñandú' }),
    })
    expect(r.estado).toBe(201)
    expect(r.cabeceras['x-del-back']).toBe('si')
    expect(ultimaPeticion.metodo).toBe('PUT')
    expect(ultimaPeticion.url).toBe('/api/v1/productos?pagina=2')
    expect(ultimaPeticion.cabeceras['x-sgip-usuario']).toBe('7')
    expect(ultimaPeticion.cabeceras.cookie).toBe('sgip_sesion=abc')
    expect(ultimaPeticion.cuerpo.toString('utf8')).toBe('{"nombre":"Tornillo ñandú"}')
  })

  it('devuelve el Set-Cookie del back tal cual: el origen único depende de eso', async () => {
    const r = await pedir('/api/v1/auth/login', { metodo: 'POST', cuerpo: Buffer.from('{}') })
    expect(r.cabeceras['set-cookie']).toEqual(['sgip_sesion=abc; HttpOnly; SameSite=Strict; Path=/api'])
  })

  it('reenvía dos Set-Cookie del back sin perder ninguno', async () => {
    const r = await pedir('/api/v1/dos-cookies')
    expect(r.cabeceras['set-cookie']).toEqual(['a=1; Path=/api', 'b=2; HttpOnly; Path=/api'])
  })

  it('reenvía una descarga binaria byte a byte con sus cabeceras', async () => {
    const r = await pedir('/api/v1/descarga')
    expect(r.estado).toBe(200)
    expect(r.cabeceras['content-type']).toBe('application/vnd.openxmlformats-officedocument.spreadsheetml.sheet')
    expect(r.cabeceras['content-disposition']).toBe('attachment; filename="informe.xlsx"')
    expect(r.cuerpo.equals(Buffer.from(Array.from({ length: 256 }, (_, i) => i)))).toBe(true)
  })

  it('reenvía un cuerpo binario (una imagen subida) sin alterarlo', async () => {
    const bytes = randomBytes(200_000)
    const r = await pedir('/api/v1/eco-binario', {
      metodo: 'POST', cabeceras: { 'Content-Type': 'multipart/form-data; boundary=x' }, cuerpo: bytes,
    })
    expect(r.estado).toBe(200)
    expect(r.cuerpo.toString('utf8')).toBe(createHash('sha256').update(bytes).digest('hex'))
  })

  it('si el back no responde, contesta 502 con un mensaje en español', async () => {
    const sinBack = await iniciarServidorEntrega({ dist, api: 'http://127.0.0.1:1', puerto: 0 })
    try {
      const r = await new Promise((resolver, rechazar) => {
        http.get({ host: '127.0.0.1', port: sinBack.address().port, path: '/api/v1/productos' }, (respuesta) => {
          const trozos = []
          respuesta.on('data', (t) => trozos.push(t))
          respuesta.on('end', () => resolver({ estado: respuesta.statusCode, cuerpo: Buffer.concat(trozos).toString('utf8') }))
        }).on('error', rechazar)
      })
      expect(r.estado).toBe(502)
      expect(r.cuerpo).toMatch(/servidor/i)
    } finally {
      await new Promise((r) => sinBack.close(r))
    }
  })
})
