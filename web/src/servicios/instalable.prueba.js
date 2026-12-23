/**
 * Lo que hace instalable a SGIP: el manifiesto, sus íconos y los enlaces de index.html. El manifiesto
 * y index.html no pueden leer tokens.css, así que llevan copias de sus colores: esta prueba las compara.
 */
import { existsSync, readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'
import { FONDO_ICONO, ICONOS, pagina } from '../../scripts/iconos.mjs'

const leerManifiesto = () => JSON.parse(readFileSync('public/manifest.webmanifest', 'utf8'))
const html = () => readFileSync('index.html', 'utf8')

const tokens = readFileSync('src/estilos/tokens.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
// El primer `:root {` es el tema claro; el primer `:root[data-tema="oscuro"]` es el oscuro (el segundo,
// dentro de la consulta de medios, vuelve a poner los valores claros).
const bloqueClaro = tokens.match(/:root\s*\{([^}]*)\}/)[1]
const bloqueOscuro = tokens.match(/:root\[data-tema="oscuro"\]\s*\{([^}]*)\}/)[1]
const token = (bloque, nombre) => bloque.match(new RegExp(`--${nombre}:\\s*(#[0-9A-Fa-f]{6})`))?.[1]

/** Ancho y alto reales de un PNG, leídos de su cabecera (IHDR). */
function medidaPng(ruta) {
  const bytes = readFileSync(ruta)
  expect(bytes.subarray(1, 4).toString('latin1'), ruta).toBe('PNG')
  return `${bytes.readUInt32BE(16)}x${bytes.readUInt32BE(20)}`
}

/** Los nombres de los bloques (chunks) de un PNG, en orden. */
function bloquesPng(bytes) {
  const nombres = []
  for (let i = 8; i < bytes.length; i += 12 + bytes.readUInt32BE(i)) nombres.push(bytes.subarray(i + 4, i + 8).toString('latin1'))
  return nombres
}

/**
 * Un PNG es opaco si su tipo de color (byte 25 de la cabecera) es 2, RGB sin canal alfa, y no trae un
 * bloque tRNS que vuelva transparente algún color. Así se sabe sin decodificar los píxeles.
 */
function esOpaco(ruta) {
  const bytes = readFileSync(ruta)
  return bytes[25] === 2 && !bloquesPng(bytes).includes('tRNS')
}

describe('el manifiesto', () => {
  it('el manifiesto tiene los campos de instalación', () => {
    const m = leerManifiesto()
    expect(m).toMatchObject({
      name: 'SGIP · Inventario y ventas',
      short_name: 'SGIP',
      id: '/',
      scope: '/',
      start_url: '/app',
      display: 'standalone',
      lang: 'es-CO',
      theme_color: '#F7F7F9',
      background_color: '#F7F7F9',
    })
    const iconos = m.icons ?? []
    const hay = (sizes, purpose) => iconos.some((i) => i.sizes === sizes && i.type === 'image/png' && i.purpose === purpose)
    expect(hay('192x192', 'any')).toBe(true)
    expect(hay('512x512', 'any')).toBe(true)
    expect(hay('512x512', 'maskable')).toBe(true)
  })

  it('cada ícono del manifiesto existe en public/ y mide lo que declara', () => {
    for (const icono of leerManifiesto().icons) {
      const ruta = `public${icono.src}`
      expect(existsSync(ruta), ruta).toBe(true)
      // Chrome descarta un ícono cuyo tamaño real no coincide con `sizes`.
      expect(medidaPng(ruta), ruta).toBe(icono.sizes)
    }
  })

  it('el ícono maskable es otro archivo, a sangre y sin transparencia', () => {
    const iconos = leerManifiesto().icons
    const any512 = iconos.find((i) => i.sizes === '512x512' && i.purpose === 'any')
    const maskable = iconos.find((i) => i.sizes === '512x512' && i.purpose === 'maskable')
    expect(maskable.src).not.toBe(any512.src)
    expect(readFileSync(`public${maskable.src}`).equals(readFileSync(`public${any512.src}`))).toBe(false)
    // Android recorta el maskable en círculo o gota: una esquina transparente se vería como un hueco.
    expect(esOpaco(`public${maskable.src}`)).toBe(true)
    // El 512 «any» sí lleva las esquinas transparentes (RGBA): por eso no sirve como maskable.
    expect(esOpaco(`public${any512.src}`)).toBe(false)
  })

  it('los colores copiados coinciden con tokens.css', () => {
    const m = leerManifiesto()
    // Al abrir, la barra y la pantalla de arranque son del mismo color, el lienzo claro.
    expect(m.theme_color).toBe(token(bloqueClaro, 'lienzo'))
    expect(m.background_color).toBe(token(bloqueClaro, 'lienzo'))
  })
})

describe('index.html', () => {
  it('index.html enlaza el manifiesto y los íconos', () => {
    const h = html()
    expect(h).toContain('rel="manifest" href="/manifest.webmanifest"')
    expect(h).toMatch(/<meta name="theme-color" media="\(prefers-color-scheme: light\)" content="#F7F7F9"/)
    expect(h).toMatch(/<meta name="theme-color" media="\(prefers-color-scheme: dark\)" content="#14121C"/)
    expect(h).toMatch(/<link rel="apple-touch-icon" href="\/iconos\/apple-touch-icon.png"/)
    expect(h).toMatch(/<link rel="icon" type="image\/png" href="\/favicon.png"/)
    expect(h).toMatch(/<meta name="apple-mobile-web-app-title" content="SGIP"/)
    expect(h).toMatch(/<meta name="description" content="[^"]+"/)
  })

  it('index.html enlaza el favicon SVG antes del PNG', () => {
    const h = html()
    const svg = h.indexOf('<link rel="icon" type="image/svg+xml" href="/favicon.svg"')
    expect(svg).toBeGreaterThan(-1)
    // El navegador que entiende SVG toma el primero que puede usar; el PNG queda para los demás.
    expect(svg).toBeLessThan(h.indexOf('<link rel="icon" type="image/png" href="/favicon.png"'))
  })

  it('los theme-color de index.html son el lienzo claro y el oscuro de tokens.css', () => {
    const h = html()
    expect(h).toContain(`media="(prefers-color-scheme: light)" content="${token(bloqueClaro, 'lienzo')}"`)
    expect(h).toContain(`media="(prefers-color-scheme: dark)" content="${token(bloqueOscuro, 'lienzo')}"`)
  })

  it('el ícono de iPhone mide 180 y el favicon 32', () => {
    expect(medidaPng('public/iconos/apple-touch-icon.png')).toBe('180x180')
    expect(medidaPng('public/favicon.png')).toBe('32x32')
  })

  it('el ícono de iPhone es opaco (iOS pinta de negro la transparencia)', () => {
    expect(esOpaco('public/iconos/apple-touch-icon.png')).toBe(true)
  })
})

// Los colores del logo: --marca-* de tokens.css, iguales en los dos temas, más el blanco.
const MARCA = ['marca-morado', 'marca-morado-claro', 'marca-naranja', 'marca-naranja-claro']
const SVG_DEL_LOGO = ['public/marca/sgip-s.svg', 'public/favicon.svg', 'public/icono.svg']

/** Cada valor de color de un SVG: atributos y declaraciones fill, stroke, stop-color… y todo #hex suelto. */
function coloresDe(svg) {
  const limpio = svg.replace(/<!--[\s\S]*?-->/g, '')
  const declarados = [...limpio.matchAll(/\b(?:fill|stroke|stop-color|flood-color|lighting-color|color)\s*[=:]\s*"?\s*([^";>]+)/g)]
    .map((m) => m[1].trim())
  const hexSueltos = [...limpio.matchAll(/(?<!url\()#[0-9A-Fa-f]+\b/g)].map((m) => m[0])
  const funciones = [...limpio.matchAll(/\b(?:rgba?|hsla?|hwb|lab|lch|oklab|oklch|color-mix)\(/gi)].map((m) => m[0])
  return { declarados, hexSueltos, funciones }
}

describe('el logo: la «S» con toldo', () => {
  const permitidos = new Set([...MARCA.map((n) => token(bloqueClaro, n)?.toUpperCase()), '#FFFFFF'])

  it('los cuatro colores del logo están en tokens.css y no cambian con el tema', () => {
    for (const n of MARCA) {
      expect(token(bloqueClaro, n), `--${n}`).toMatch(/^#[0-9A-F]{6}$/i)
      expect(token(bloqueOscuro, n), `--${n} en oscuro`).toBe(token(bloqueClaro, n))
    }
    expect(token(bloqueClaro, 'marca-morado')).toBe('#6C54DF')
    expect(token(bloqueClaro, 'marca-morado-claro')).toBe('#A996FC')
    expect(token(bloqueClaro, 'marca-naranja')).toBe('#FF9D2C')
    expect(token(bloqueClaro, 'marca-naranja-claro')).toBe('#FFB662')
  })

  it('la regla de colores atrapa lo que no es de la marca', () => {
    const malo = '<svg><path fill="#fff"/><path stroke="red"/><stop stop-color="rgb(0,0,0)"/><g style="fill:#123456"/></svg>'
    const { declarados, hexSueltos, funciones } = coloresDe(malo)
    expect(declarados).toEqual(['#fff', 'red', 'rgb(0,0,0)', '#123456'])
    expect(hexSueltos).toEqual(['#fff', '#123456'])
    expect(funciones).toEqual(['rgb('])
    expect(coloresDe('<path fill="url(#cinta)"/>').hexSueltos).toEqual([])
  })

  it.each(SVG_DEL_LOGO)('los SVG del logo usan solo colores de marca: %s', (ruta) => {
    const { declarados, hexSueltos, funciones } = coloresDe(readFileSync(ruta, 'utf8'))
    expect(declarados.length, `${ruta} no declara colores`).toBeGreaterThan(0)
    for (const valor of declarados) {
      // Un degradado (url(#id) del mismo archivo) vale: sus paradas también pasan por esta regla.
      if (valor === 'none' || /^url\(#[\w-]+\)$/.test(valor)) continue
      expect(valor, `${ruta}: ${valor}`).toMatch(/^#[0-9A-F]{6}$/i)
      expect(permitidos.has(valor.toUpperCase()), `${ruta}: ${valor} no es un color de marca`).toBe(true)
    }
    for (const hex of hexSueltos) expect(permitidos.has(hex.toUpperCase()), `${ruta}: ${hex}`).toBe(true)
    expect(funciones, ruta).toEqual([])
  })

  // Como archivo (favicon, <img>) el SVG se lee como XML estricto: un «--» dentro de un comentario, que el
  // HTML perdona, lo deja sin dibujar.
  it.each(SVG_DEL_LOGO)('%s es XML bien formado', (ruta) => {
    const doc = new DOMParser().parseFromString(readFileSync(ruta, 'utf8'), 'image/svg+xml')
    expect(doc.getElementsByTagName('parsererror').length, ruta).toBe(0)
    expect(doc.documentElement.nodeName, ruta).toBe('svg')
  })

  it.each(['public/marca/sgip-s.svg', 'public/favicon.svg'])('%s es cuadrado y de fondo transparente', (ruta) => {
    const svg = readFileSync(ruta, 'utf8')
    const [, , w, h] = svg.match(/<svg\b[^>]*\sviewBox="([-\d.]+) ([-\d.]+) ([\d.]+) ([\d.]+)"/).slice(1).map(Number)
    expect(w).toBe(h)
    // Sin un rectángulo de fondo que cubra todo el lienzo.
    expect(svg).not.toMatch(new RegExp(`<rect\\b[^>]*width="${w}"[^>]*height="${h}"`))
  })

  it('el ícono de la app es la «S» sobre el cuadrado --marca-morado', () => {
    const svg = readFileSync('public/icono.svg', 'utf8')
    const [, , w, h] = svg.match(/<svg\b[^>]*\sviewBox="([-\d.]+) ([-\d.]+) ([\d.]+) ([\d.]+)"/).slice(1).map(Number)
    expect(w).toBe(h)
    const fondo = svg.match(new RegExp(`<rect width="${w}" height="${h}" rx="[\\d.]+" fill="(#[0-9A-Fa-f]{6})"`))?.[1]
    expect(fondo).toBe(token(bloqueClaro, 'marca-morado'))
    expect(FONDO_ICONO).toBe(token(bloqueClaro, 'marca-morado'))
  })
})

describe('el generador de íconos', () => {
  const fuentes = Object.fromEntries(['icono.svg', 'favicon.svg'].map((f) => [f, readFileSync(`public/${f}`, 'utf8')]))
  const svg = fuentes['icono.svg']

  it('cada PNG sale de su SVG: el favicon del favicon y los demás del ícono de la app', () => {
    const fuenteDe = Object.fromEntries(ICONOS.map((i) => [i.archivo, i.fuente]))
    expect(fuenteDe).toEqual({
      'iconos/icono-192.png': 'icono.svg',
      'iconos/icono-512.png': 'icono.svg',
      'iconos/icono-maskable-512.png': 'icono.svg',
      'iconos/apple-touch-icon.png': 'icono.svg',
      'favicon.png': 'favicon.svg',
    })
    for (const icono of ICONOS) expect(() => pagina(fuentes[icono.fuente], icono)).not.toThrow()
  })

  it('la página del generador pone el ícono a la medida pedida', () => {
    const html = pagina(svg, { lado: 512, escala: 0.8, aSangre: true, fuente: 'icono.svg' })
    expect(html).toContain('width="409.6" height="409.6"')
    expect(html).not.toContain('width="512" height="512"')
    expect(html).toContain(`background:${FONDO_ICONO}`)
    expect(pagina(svg, { lado: 192, escala: 1, aSangre: false, fuente: 'icono.svg' })).toContain('background:transparent')
    // Al 100 % del 512 la medida no cambia, y no por eso es un error.
    expect(() => pagina(svg, { lado: 512, escala: 1, aSangre: false, fuente: 'icono.svg' })).not.toThrow()
  })

  it.each(['icono.svg', 'favicon.svg'])('el generador falla claro, y nombra el archivo, si %s ya no trae width="512" height="512"', (fuente) => {
    const otro = fuentes[fuente].replace(/(<svg\b[^>]*)width="512" height="512"/, '$1width="100%" height="100%"')
    expect(otro).not.toBe(fuentes[fuente])
    expect(() => pagina(otro, { lado: 32, escala: 1, aSangre: false, fuente })).toThrow(`public/${fuente}`)
    expect(() => pagina(otro, { lado: 32, escala: 1, aSangre: false, fuente })).toThrow(/width="512" height="512"/)
  })
})
