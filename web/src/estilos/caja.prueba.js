import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const css = readFileSync('src/estilos/comun.css', 'utf8')
const regla = (selector) => new RegExp(`${selector.replace(/[.:()[\]]/g, '\\$&')}\\s*\\{([^}]*)\\}`).exec(css)?.[1]

describe('estilos de las pestañas (comun.css)', () => {
  it('el foco de las pestañas se ve: contorno con el acento (más de 3:1), no con el halo claro', () => {
    const foco = regla('.pestana:focus-visible')
    expect(foco).toMatch(/outline:[^;]*var\(--acento\)/)
    expect(foco).not.toMatch(/acento-sutil/)
  })
})

describe('selector de cliente de la caja (caja.css)', () => {
  const caja = readFileSync('src/estilos/caja.css', 'utf8')
  it('el marcado (fondo y ✓) sigue a aria-pressed, no a una clase', () => {
    expect(caja).toMatch(/\.caja-opcion\[aria-pressed="true"\]\s*\{[^}]*var\(--acento-sutil\)/)
    expect(caja).toMatch(/\.caja-opcion\[aria-pressed="true"\]::before\s*\{\s*content:\s*"✓ "/)
  })
})

describe('cuadrícula de productos de la caja (caja.css)', () => {
  const caja = readFileSync('src/estilos/caja.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
  it('es una rejilla adaptable que en el celular queda en 2 columnas, sin colores sueltos', () => {
    expect(caja).toMatch(/\.caja-cuadricula\s*\{[^}]*repeat\(auto-fill,\s*minmax\(/)
    const movil = caja.slice(caja.indexOf('@media (max-width: 48rem)'))
    expect(movil).toMatch(/\.caja-cuadricula\s*\{\s*grid-template-columns:\s*repeat\(2,\s*minmax\(0,\s*1fr\)\)/)
    const reglas = caja.slice(caja.indexOf('.caja-cuadricula {'), caja.indexOf('.caja-tarjeta-precio'))
    expect(reglas).not.toMatch(/#[0-9a-f]{3,8}\b|rgba?\(/i)
  })
})
