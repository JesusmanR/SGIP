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

describe('resumen de la caja y «Lo que lleva» (caja.css)', () => {
  const caja = readFileSync('src/estilos/caja.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
  /** Las declaraciones de la primera regla con exactamente ese selector, como objeto { propiedad: valor }. */
  function declaraciones(selector) {
    const escapado = selector.replace(/[.:()[\]*+]/g, '\\$&')
    const cuerpo = new RegExp(`(?:^|\\})\\s*${escapado}\\s*\\{([^}]*)\\}`).exec(caja)?.[1] ?? ''
    return Object.fromEntries(cuerpo.split(';').map((d) => d.trim()).filter(Boolean).map((d) => {
      const i = d.indexOf(':')
      return [d.slice(0, i).trim(), d.slice(i + 1).trim().replace(/\s+/g, ' ')]
    }))
  }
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

  it('el ticket se desplaza por dentro con una altura corta, y la rueda sigue a la columna al llegar al final', () => {
    const lista = declaraciones('.caja-ticket-lista')
    expect(lista['max-height']).toBe('min(9rem, 20vh)')
    expect(lista['overflow-y']).toBe('auto')
    expect(lista).not.toHaveProperty('overscroll-behavior')
  })

  it('en la columna angosta las cifras del ticket no se parten: «Quitar» va arriba y la cantidad y el total abajo', () => {
    const fila = declaraciones('.caja-ticket-fila')
    expect(fila['grid-template-columns']).toBe('minmax(0, 1fr) auto')
    expect(fila['grid-template-areas']).toBe('"nombre quitar" "detalle total"')
    expect(declaraciones('.caja-ticket-detalle')).not.toHaveProperty('overflow-wrap')
    expect(declaraciones('.caja-ticket-total')['white-space']).toBe('nowrap')
  })

  it('el ticket, cuando se desplaza, muestra el foco del teclado con el acento', () => {
    const foco = declaraciones('.caja-ticket-lista:focus-visible')
    expect(foco.outline).toBe('3px solid var(--acento)')
  })

  it('el resalte usa el acento suave y no se anima con movimiento reducido', () => {
    expect(declaraciones('.caja-ticket-destello').background).toBe('var(--acento-sutil)')
    expect(bloque('(prefers-reduced-motion: reduce)')).toMatch(/\.caja-ticket-destello\s*\{\s*animation:\s*none;?\s*\}/)
  })

  it('la columna del resumen se pega bajo la barra superior, no detrás de ella (WCAG 2.4.11)', () => {
    const columna = declaraciones('.caja-columna-resumen')
    expect(columna.position).toBe('sticky')
    expect(columna.top).toBe('calc(var(--alto-barra-real, var(--alto-barra)) + var(--espacio-4))')
    expect(columna['max-height']).toBe('calc(100vh - var(--alto-barra-real, var(--alto-barra)) - 2 * var(--espacio-4))')
  })

  it('la columna conserva el relleno que deja sitio al anillo de foco y «Cobrar» no se pega abajo', () => {
    const columna = declaraciones('.caja-columna-resumen')
    expect(columna.padding).toBe('var(--espacio-2)')
    expect(columna.margin).toBe('calc(-1 * var(--espacio-2))')
    expect(caja).not.toMatch(/\.caja-cobrar-bloque\s*\{[^}]*position:\s*sticky/)
  })

  it('las reglas del ticket solo usan colores de tokens.css', () => {
    const reglas = caja.slice(caja.indexOf('.caja-ticket {'), caja.indexOf('@keyframes caja-ticket-destello'))
    expect(reglas).not.toMatch(/#[0-9a-f]{3,8}\b|rgba?\(|hsla?\(/i)
  })
})
