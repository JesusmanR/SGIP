// @vitest-environment node
//
// El service worker (public/sw.js) es un script clásico del navegador: aquí se ejecuta con node:vm en un
// contexto que imita lo mínimo de un service worker (self, fetch, Response, URL). No usa la Cache Storage:
// `caches` es un espía que cuenta cada acceso y falla, por si algún día alguien la usa sin querer.
import { readFileSync } from 'node:fs'
import vm from 'node:vm'
import { describe, expect, it, vi } from 'vitest'

const ORIGEN = 'http://127.0.0.1:5173'

/** Carga sw.js en un contexto nuevo y devuelve sus manejadores y los espías. */
function cargarSw() {
  const codigo = readFileSync('public/sw.js', 'utf8')
  const manejadores = {}
  const usosCaches = { cuenta: 0 }
  const contexto = {
    addEventListener: (tipo, manejador) => {
      manejadores[tipo] = manejador
    },
    skipWaiting: vi.fn(() => Promise.resolve()),
    clients: { claim: vi.fn(() => Promise.resolve('reclamado')) },
    location: { origin: ORIGEN },
    fetch: vi.fn(),
    Response,
    URL,
    console,
  }
  Object.defineProperty(contexto, 'caches', {
    get() {
      usosCaches.cuenta++
      throw new Error('sw.js no debe usar la Cache Storage')
    },
  })
  contexto.self = contexto
  vm.createContext(contexto)
  vm.runInContext(codigo, contexto, { filename: 'sw.js' })
  expect(typeof manejadores.fetch, 'sw.js registra un manejador de fetch').toBe('function')
  return { manejadores, contexto, usosCaches }
}

/** Un evento fetch simulado: respondWith guarda lo que recibe. */
function eventoFetch(url, mode = 'navigate') {
  return { request: { url, mode, method: 'GET' }, respondWith: vi.fn() }
}

/** Navega a `ruta` con la red caída y devuelve el HTML del aviso. */
async function avisoSinConexion() {
  const { manejadores, contexto } = cargarSw()
  contexto.fetch.mockRejectedValue(new TypeError('Failed to fetch'))
  const evento = eventoFetch(`${ORIGEN}/ventas`)
  manejadores.fetch(evento)
  const respuesta = await evento.respondWith.mock.calls[0][0]
  return respuesta.text()
}

const tokens = readFileSync('src/estilos/tokens.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
// Igual que instalable.prueba.js: el primer `:root {` es el claro; el primer `:root[data-tema="oscuro"]`, el oscuro.
const bloqueClaro = (css) => css.match(/:root\s*\{([^}]*)\}/)[1]
const bloqueOscuro = (css) => css.match(/:root\[data-tema="oscuro"\]\s*\{([^}]*)\}/)[1]
const token = (bloque, nombre) => bloque.match(new RegExp(`--${nombre}:\\s*(#[0-9A-Fa-f]{6})`))?.[1]

/** Ejecuta el script en línea del aviso con un documento, un tema guardado y un tema del aparato simulados. */
function correrScriptTema(html, { guardado = null, aparatoOscuro = false, almacenFalla = false } = {}) {
  const script = html.match(/<script>([\s\S]*?)<\/script>/)[1]
  const atributos = {}
  const meta = { content: '#F7F7F9', setAttribute: (n, v) => (meta[n] = v) }
  const documento = {
    documentElement: { setAttribute: (n, v) => (atributos[n] = v), style: {} },
    querySelector: (selector) => (selector === 'meta[name="theme-color"]' ? meta : null),
    getElementById: () => null,
  }
  const almacen = {
    getItem: (clave) => {
      if (almacenFalla) throw new Error('almacenamiento bloqueado')
      return clave === 'sgip.tema' ? guardado : null
    },
  }
  const matchMedia = (consulta) => ({ matches: consulta === '(prefers-color-scheme: dark)' && aparatoOscuro })
  const ventana = { matchMedia }
  const contexto = { document: documento, localStorage: almacen, matchMedia, window: ventana, location: {} }
  vm.createContext(contexto)
  vm.runInContext(script, contexto)
  return { tema: atributos['data-tema'], barra: meta.content }
}

describe('ciclo de vida', () => {
  it('al instalarse no espera', () => {
    const { manejadores, contexto } = cargarSw()
    manejadores.install({ waitUntil: vi.fn() })
    expect(contexto.skipWaiting).toHaveBeenCalled()
  })

  it('al activarse toma el control', async () => {
    const { manejadores, contexto } = cargarSw()
    const waitUntil = vi.fn()
    manejadores.activate({ waitUntil })
    expect(contexto.clients.claim).toHaveBeenCalled()
    await expect(waitUntil.mock.calls[0][0]).resolves.toBe('reclamado')
  })
})

describe('peticiones', () => {
  it('una navegación con red responde la red', async () => {
    const { manejadores, contexto } = cargarSw()
    const deLaRed = new Response('página de SGIP')
    contexto.fetch.mockResolvedValue(deLaRed)
    const evento = eventoFetch(`${ORIGEN}/ventas`)
    manejadores.fetch(evento)
    expect(evento.respondWith).toHaveBeenCalledTimes(1)
    expect(contexto.fetch).toHaveBeenCalledWith(evento.request)
    await expect(evento.respondWith.mock.calls[0][0]).resolves.toBe(deLaRed)
  })

  it('una respuesta de error o una redirección de la red sale tal cual, nunca el aviso', async () => {
    // El aviso es solo para la red caída: un 404, un 500 o una redirección son respuestas del servidor.
    // Una redirección de navegación llega como `opaqueredirect` (status 0), que `new Response` no puede crear.
    const respuestas = [
      new Response('no existe', { status: 404 }),
      new Response('falló', { status: 500 }),
      new Response(null, { status: 302, headers: { Location: `${ORIGEN}/acceso` } }),
      { type: 'opaqueredirect', status: 0, ok: false },
    ]
    for (const deLaRed of respuestas) {
      const { manejadores, contexto } = cargarSw()
      contexto.fetch.mockResolvedValue(deLaRed)
      const evento = eventoFetch(`${ORIGEN}/ventas`)
      manejadores.fetch(evento)
      await expect(evento.respondWith.mock.calls[0][0], `status ${deLaRed.status}`).resolves.toBe(deLaRed)
    }
  })

  it('una navegación sin red responde el aviso', async () => {
    const { manejadores, contexto } = cargarSw()
    contexto.fetch.mockRejectedValue(new TypeError('Failed to fetch'))
    const evento = eventoFetch(`${ORIGEN}/caja`)
    manejadores.fetch(evento)
    const respuesta = await evento.respondWith.mock.calls[0][0]
    expect(respuesta.status).toBe(200)
    expect(respuesta.headers.get('Content-Type')).toBe('text/html; charset=utf-8')
    const html = await respuesta.text()
    expect(html).toContain('No se pudo conectar con SGIP.')
    expect(html).toContain('Revisa tu internet y vuelve a intentarlo.')
    expect(html).toMatch(/<button[^>]*>Reintentar<\/button>/)
    expect(html).toContain('location.reload()')
  })

  it('deja pasar las navegaciones a /api', () => {
    const { manejadores, contexto } = cargarSw()
    contexto.fetch.mockResolvedValue(new Response('ok'))
    for (const ruta of ['/api', '/api/v1/ventas/7/pdf', '/api?x=1']) {
      const evento = eventoFetch(`${ORIGEN}${ruta}`)
      manejadores.fetch(evento)
      expect(evento.respondWith, ruta).not.toHaveBeenCalled()
    }
    const parecida = eventoFetch(`${ORIGEN}/apis-externas`)
    manejadores.fetch(parecida)
    expect(parecida.respondWith).toHaveBeenCalledTimes(1)
  })

  it('no atiende lo que no es navegación', () => {
    const { manejadores } = cargarSw()
    for (const ruta of ['/assets/x.js', '/api/v1/productos']) {
      const evento = eventoFetch(`${ORIGEN}${ruta}`, 'cors')
      manejadores.fetch(evento)
      expect(evento.respondWith, ruta).not.toHaveBeenCalled()
    }
  })

  it('no atiende otro origen', () => {
    const { manejadores } = cargarSw()
    const evento = eventoFetch('https://otro.ejemplo/')
    manejadores.fetch(evento)
    expect(evento.respondWith).not.toHaveBeenCalled()
  })

  it('nunca usa la Cache Storage', async () => {
    const { manejadores, contexto, usosCaches } = cargarSw()
    manejadores.install({ waitUntil: vi.fn() })
    manejadores.activate({ waitUntil: vi.fn() })
    contexto.fetch.mockResolvedValueOnce(new Response('ok'))
    contexto.fetch.mockRejectedValue(new TypeError('Failed to fetch'))
    const eventos = [
      eventoFetch(`${ORIGEN}/ventas`),
      eventoFetch(`${ORIGEN}/caja`),
      eventoFetch(`${ORIGEN}/api/v1/ventas/7/pdf`),
      eventoFetch(`${ORIGEN}/apis-externas`),
      eventoFetch(`${ORIGEN}/assets/x.js`, 'cors'),
      eventoFetch('https://otro.ejemplo/'),
    ]
    for (const evento of eventos) {
      manejadores.fetch(evento)
      for (const [promesa] of evento.respondWith.mock.calls) await promesa
    }
    expect(usosCaches.cuenta).toBe(0)
  })
})

describe('el aviso sin conexión', () => {
  it('el aviso no enlaza archivos externos', async () => {
    const html = await avisoSinConexion()
    expect(html).not.toMatch(/<link[^>]*rel="stylesheet"/)
    expect(html).not.toMatch(/<script[^>]*\ssrc/)
    expect(html).not.toMatch(/<img[^>]*\ssrc/)
    expect(html).not.toContain('@font-face')
    // url(#id) apunta a un degradado de la misma página; cualquier otra url() sería un recurso externo.
    expect(html).not.toMatch(/url\((?!#)/)
  })

  it('el aviso toma el tema guardado', async () => {
    const html = await avisoSinConexion()
    expect(html).toContain('sgip.tema')
    expect(html).toContain('prefers-color-scheme')
    for (const color of ['#F7F7F9', '#14121C', '#6C54DF', '#A594FF', '#1E1B2E', '#ECEAF5', '#FFFFFF']) {
      expect(html).toContain(color)
    }
    expect(correrScriptTema(html, { guardado: 'oscuro', aparatoOscuro: false }).tema).toBe('oscuro')
    expect(correrScriptTema(html, { guardado: 'claro', aparatoOscuro: true }).tema).toBe('claro')
    expect(correrScriptTema(html, { aparatoOscuro: true }).tema).toBe('oscuro')
    expect(correrScriptTema(html, { aparatoOscuro: false }).tema).toBe('claro')
    expect(correrScriptTema(html, { guardado: 'morado', aparatoOscuro: true }).tema).toBe('oscuro')
    expect(correrScriptTema(html, { almacenFalla: true, aparatoOscuro: true }).tema).toBe('oscuro')
  })

  it('los colores del aviso coinciden con tokens.css, tema por tema', async () => {
    const html = await avisoSinConexion()
    const css = html.match(/<style>([\s\S]*?)<\/style>/)[1]
    const nombres = ['lienzo', 'tinta', 'acento', 'sobre-acento']
    for (const nombre of nombres) {
      expect(token(bloqueClaro(css), nombre), `claro --${nombre}`).toBe(token(bloqueClaro(tokens), nombre))
      expect(token(bloqueOscuro(css), nombre), `oscuro --${nombre}`).toBe(token(bloqueOscuro(tokens), nombre))
    }
  })

  it('el CSS del aviso no arrastra restos: cada clase está en su marcado y cada variable se usa', async () => {
    const html = await avisoSinConexion()
    const css = html.match(/<style>([\s\S]*?)<\/style>/)[1]
    const cuerpo = html.slice(html.indexOf('<body>'))
    const clases = new Set([...cuerpo.matchAll(/\sclass="([^"]+)"/g)].flatMap((m) => m[1].split(/\s+/)))
    for (const [, clase] of css.matchAll(/\.([a-z][\w-]*)\s*[{,:\s]/gi)) {
      expect(clases.has(clase), `.${clase} no aparece en el aviso`).toBe(true)
    }
    for (const [, variable] of css.matchAll(/(--[\w-]+):/g)) {
      expect(css, `${variable} se define y no se usa`).toContain(`var(${variable})`)
    }
  })

  it('el aviso pone la barra del color de su tema', async () => {
    const html = await avisoSinConexion()
    const meta = html.indexOf('<meta name="theme-color"')
    expect(meta).toBeGreaterThan(-1)
    // El script busca la etiqueta al correr: tiene que estar antes que él.
    expect(meta).toBeLessThan(html.indexOf('<script>'))
    expect(correrScriptTema(html, { guardado: 'oscuro' }).barra).toBe(token(bloqueOscuro(tokens), 'lienzo'))
    expect(correrScriptTema(html, { guardado: 'claro', aparatoOscuro: true }).barra).toBe(token(bloqueClaro(tokens), 'lienzo'))
    expect(correrScriptTema(html, { guardado: 'oscuro' }).barra).toBe('#14121C')
    expect(correrScriptTema(html, { guardado: 'claro' }).barra).toBe('#F7F7F9')
  })

  it('la «S» del aviso es copia de marca/sgip-s.svg y no se lee en voz alta', async () => {
    const html = await avisoSinConexion()
    const enLinea = html.match(/<svg\b[^>]*>[\s\S]*?<\/svg>/)?.[0] ?? ''
    const etiqueta = (svg) => svg.match(/<svg\b[^>]*>/)?.[0] ?? ''
    const viewBox = (svg) => etiqueta(svg).match(/\sviewBox="([^"]+)"/)?.[1]
    // Lo de adentro, sin comentarios y con los espacios normalizados.
    const interior = (svg) => svg.replace(/<!--[\s\S]*?-->/g, '').replace(/^[\s\S]*?<svg\b[^>]*>|<\/svg>[\s\S]*$/g, '')
      .replace(/\s+/g, ' ').replace(/>\s+</g, '><').trim()
    const marca = readFileSync('public/marca/sgip-s.svg', 'utf8')
    expect(etiqueta(enLinea)).toContain('aria-hidden="true"')
    expect(etiqueta(enLinea)).toContain('focusable="false"')
    expect(viewBox(enLinea)).toBe(viewBox(marca))
    expect(interior(enLinea).length).toBeGreaterThan(0)
    expect(interior(enLinea)).toBe(interior(marca))
  })
})
