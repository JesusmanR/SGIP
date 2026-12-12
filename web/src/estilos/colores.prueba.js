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
const COLOR = /#(?:[0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{3,4})\b|\brgba?\(/

describe('guarda de colores', () => {
  it('encuentra hojas que revisar', () => {
    expect(sueltas.length).toBeGreaterThan(5)
  })

  it.each(sueltas)('%s no escribe colores sueltos', (ruta) => {
    const css = readFileSync(ruta, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
    expect(css.match(COLOR)?.[0] ?? null).toBeNull()
  })
})
