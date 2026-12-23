/**
 * Lo que hace instalable a SGIP: el manifiesto, sus íconos y los enlaces de index.html. El manifiesto
 * y index.html no pueden leer tokens.css, así que llevan copias de sus colores: esta prueba las compara.
 */
import { existsSync, readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'
import { FONDO_SELLO, pagina } from '../../scripts/iconos.mjs'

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

describe('el sello fuente y su generador', () => {
  const svg = readFileSync('public/icono.svg', 'utf8')

  it('los colores del sello son --sello-fondo y --sobre-chrome del tema claro', () => {
    const selloFondo = token(bloqueClaro, 'sello-fondo')
    const sobreChrome = token(bloqueClaro, 'sobre-chrome')
    expect(selloFondo).toMatch(/^#[0-9A-F]{6}$/i)
    expect(sobreChrome).toMatch(/^#[0-9A-F]{6}$/i)
    expect(svg.match(/<rect width="31" height="31" rx="9" fill="(#[0-9A-Fa-f]{6})"/)?.[1]).toBe(selloFondo)
    expect(svg.match(/<g fill="(#[0-9A-Fa-f]{6})">/)?.[1]).toBe(sobreChrome)
    expect(FONDO_SELLO).toBe(selloFondo)
  })

  it('la página del generador pone el sello a la medida pedida', () => {
    const html = pagina(svg, { lado: 512, escala: 0.8, aSangre: true })
    expect(html).toContain('width="409.6" height="409.6"')
    expect(html).not.toContain('width="512" height="512"')
    expect(html).toContain(`background:${FONDO_SELLO}`)
    expect(pagina(svg, { lado: 192, escala: 1, aSangre: false })).toContain('background:transparent')
    // Al 100 % del 512 la medida no cambia, y no por eso es un error.
    expect(() => pagina(svg, { lado: 512, escala: 1, aSangre: false })).not.toThrow()
  })

  it('el generador falla claro si el SVG ya no trae width="512" height="512"', () => {
    const otro = svg.replace('width="512" height="512"', 'width="100%" height="100%"')
    expect(() => pagina(otro, { lado: 192, escala: 1, aSangre: false })).toThrow(/width="512" height="512"/)
  })
})
