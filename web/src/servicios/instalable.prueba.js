/**
 * Lo que hace instalable a SGIP: el manifiesto, sus íconos y los enlaces de index.html. El manifiesto
 * y index.html no pueden leer tokens.css, así que llevan copias de sus colores: esta prueba las compara.
 */
import { existsSync, readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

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
      theme_color: '#6C54DF',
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

  it('los colores copiados coinciden con tokens.css', () => {
    const m = leerManifiesto()
    expect(m.theme_color).toBe(token(bloqueClaro, 'sello-fondo'))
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
})
