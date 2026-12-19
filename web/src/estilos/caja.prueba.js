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

describe('resumen de la caja con «Lo que lleva» (caja.css)', () => {
  const caja = readFileSync('src/estilos/caja.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
  function bloque(condicion) {
    const i = caja.indexOf(`@media ${condicion}`)
    if (i < 0) return ''
    let nivel = 0
    for (let j = caja.indexOf('{', i); j < caja.length; j++) {
      if (caja[j] === '{') nivel++
      else if (caja[j] === '}' && --nivel === 0) return caja.slice(caja.indexOf('{', i) + 1, j)
    }
    return ''
  }

  it('el ticket se desplaza por dentro con una altura máxima', () => {
    expect(caja).toMatch(/\.caja-ticket-lista\s*\{[^}]*max-height:[^;]+;[^}]*overflow-y:\s*auto/)
  })

  it('el resalte de la línea nueva no se anima con movimiento reducido', () => {
    expect(bloque('(prefers-reduced-motion: reduce)')).toMatch(/\.caja-ticket-destello\s*\{\s*animation:\s*none/)
  })

  it('en dos columnas «Cobrar» queda pegado abajo del resumen, con fondo, y el foco no queda tapado', () => {
    const escritorio = bloque('(min-width: 64rem)')
    const regla = /\.caja-cobrar-bloque\s*\{([^}]*)\}/.exec(escritorio)?.[1] ?? ''
    expect(regla).toMatch(/position:\s*sticky/)
    expect(regla).toMatch(/bottom:\s*0/)
    expect(regla).toMatch(/background:\s*var\(--tarjeta\)/)
    expect(escritorio).toMatch(/\.caja-columna-resumen\s*\{[^}]*scroll-padding-bottom:/)
  })

  it('las reglas del ticket solo usan colores de tokens.css', () => {
    const reglas = caja.slice(caja.indexOf('.caja-ticket {'), caja.indexOf('@keyframes caja-ticket-destello'))
    expect(reglas).not.toMatch(/#[0-9a-f]{3,8}\b|rgba?\(|hsla?\(/i)
  })
})
