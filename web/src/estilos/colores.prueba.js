/**
 * Guarda de colores: todo color vive en tokens.css (ADR-0009). Ninguna otra
 * hoja del front escribe un hexadecimal ni un rgb()/rgba().
 */
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'

function hojas(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap((e) => {
    const ruta = join(dir, e.name)
    if (e.isDirectory()) return hojas(ruta)
    return e.name.endsWith('.css') ? [ruta] : []
  })
}

const sueltas = hojas('src').filter((r) => !r.replace(/\\/g, '/').endsWith('estilos/tokens.css'))
// No cuenta `url(#id)` ni entidades `&#…;`; rgb/rgba en cualquier caja.
const COLOR = /(?<!&|url\()#(?:[0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{3,4})\b|\brgba?\(/i

describe('guarda de colores', () => {
  it('la regla detecta un color suelto y deja pasar url(#id)', () => {
    expect(COLOR.test('a{color:#fff}')).toBe(true)
    expect(COLOR.test('a{color:RGBA(0,0,0,.5)}')).toBe(true)
    expect(COLOR.test('a{fill:url(#grad)}')).toBe(false)
  })

  it('el trazo del tono morado es el acento', () => {
    const tokens = readFileSync('src/estilos/tokens.css', 'utf8')
    const valor = (n) => tokens.match(new RegExp(`--${n}:\\s*(#[0-9A-Fa-f]{6})`))?.[1]?.toUpperCase()
    expect(valor('acento')).toMatch(/^#[0-9A-F]{6}$/)
    expect(valor('tono-morado-trazo')).toBe(valor('acento'))
  })

  it('encuentra hojas que revisar', () => {
    expect(sueltas.length).toBeGreaterThan(5)
  })

  it.each(sueltas)('%s no escribe colores sueltos', (ruta) => {
    const css = readFileSync(ruta, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
    expect(css.match(COLOR)?.[0] ?? null).toBeNull()
  })
})
