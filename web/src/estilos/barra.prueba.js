/**
 * La barra superior en el celular cabe en una sola fila (390 px), con el orden
 * [Menú] [insignia] [migas] [buscar] [tema] [Nuevo]; abierto, el buscador va en su
 * propia fila al final. Se lee el CSS tal cual: jsdom no calcula el diseño.
 */
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const leer = (nombre) => readFileSync(`src/estilos/${nombre}.css`, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')

function media(css, condicion) {
  const i = css.indexOf(`@media ${condicion}`)
  if (i < 0) return undefined
  let nivel = 0
  for (let j = css.indexOf('{', i); j < css.length; j++) {
    if (css[j] === '{') nivel++
    else if (css[j] === '}' && --nivel === 0) return css.slice(css.indexOf('{', i) + 1, j)
  }
  return undefined
}
const cuerpoDe = (css, selector) => {
  const esc = selector.replace(/[.:()[\]"=*+>]/g, '\\$&')
  return new RegExp(`(?:^|[}\\n,])\\s*${esc}\\s*\\{([^}]*)\\}`).exec(css)?.[1]
}

const armazon = leer('armazon')
const buscador = leer('buscador-global')
const movil = media(armazon, '(max-width: 48rem)')
const movilBuscador = media(buscador, '(max-width: 48rem)')

describe('barra superior en el celular', () => {
  it('el hueco entre columnas es de 8 px', () => {
    expect(cuerpoDe(movil, '.armazon-barra')).toMatch(/gap:\s*var\(--espacio-2\)\s*;/)
  })

  it('«Menú» es un botón de ícono de 44 px', () => {
    const cuerpo = cuerpoDe(armazon, '.armazon-boton-menu')
    expect(cuerpo).toMatch(/width:\s*var\(--toque-minimo\)/)
    expect(cuerpo).toMatch(/padding:\s*0\s*;/)
  })

  it('con el buscador abierto, su zona va en una fila propia al final', () => {
    const cuerpo = cuerpoDe(movilBuscador, '.top-search-zona--abierta')
    expect(cuerpo).toMatch(/flex-basis:\s*100%/)
    expect(cuerpo).toMatch(/order:\s*\d+/)
  })

  it('«Nuevo» y el tema no se encogen', () => {
    expect(cuerpoDe(armazon, '.menu-nuevo')).toMatch(/flex:\s*none/)
    expect(cuerpoDe(armazon, '.boton-tema')).toMatch(/flex:\s*none/)
  })
})

describe('puntero táctil en la barra', () => {
  const tactil = media(armazon, '(pointer: coarse)')
  it.each(['.quick-add'])('%s llega a 44 px', (s) => {
    expect(cuerpoDe(tactil, s)).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })
  it('el campo del buscador llega a 44 px', () => {
    const t = media(buscador, '(pointer: coarse)')
    expect(cuerpoDe(t, '.top-search')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })
})

describe('insignia de la prueba que enlaza a «Mi plan»', () => {
  const insignia = leer('contador-prueba')
  it.each(['(max-width: 48rem)', '(pointer: coarse)'])('con %s se toca en 44 px', (condicion) => {
    expect(cuerpoDe(media(insignia, condicion) ?? '', 'a.account-badge')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })
  it('en escritorio conserva sus 42 px', () => {
    expect(cuerpoDe(insignia, '.account-badge')).toMatch(/min-height:\s*42px/)
  })
  it('el foco se ve: usa el anillo común de los enlaces y no lo quita', () => {
    expect(leer('tokens')).toMatch(/:where\(a,[^)]*\):focus-visible\s*\{[^}]*outline:\s*2px solid var\(--acento\)/)
    expect(insignia).not.toMatch(/outline:\s*(none|0)/)
  })
  it('los últimos 5 días toma el color de aviso', () => {
    expect(cuerpoDe(insignia, '.contador-prueba--por-terminar')).toMatch(/background:\s*var\(--aviso-fondo\)/)
  })
})

describe('marca y avatar del menú', () => {
  it('la «S» de la marca mide 31 px y no se encoge; es una imagen, así que no pinta fondo propio', () => {
    const s = cuerpoDe(armazon, '.marca .marca-sgip__s')
    expect(s).toMatch(/width:\s*31px/)
    expect(s).toMatch(/height:\s*31px/)
    expect(s).toMatch(/flex:\s*none/)
    expect(s).not.toMatch(/background/)
    expect(cuerpoDe(armazon, '.marca')).toMatch(/gap:\s*var\(--espacio-2\)/)
  })
  it('ya no queda el sello de tres barras ni su token', () => {
    expect(armazon).not.toMatch(/marca-sello/)
    expect(armazon).not.toMatch(/--sello-fondo/)
  })
  it('el avatar usa --avatar-fondo con texto --sobre-chrome', () => {
    const c = cuerpoDe(armazon, '.menu-avatar')
    expect(c).toMatch(/background:\s*var\(--avatar-fondo\)/)
    expect(c).toMatch(/color:\s*var\(--sobre-chrome\)/)
  })
  it('un logo de imagen no lleva fondo de acento', () => {
    expect(cuerpoDe(armazon, '.menu-negocio > img')).toMatch(/background:\s*var\(--tarjeta\)/)
  })
})

describe('tarjetas', () => {
  it('una tabla dentro de una tarjeta no repite la sombra', () => {
    expect(readFileSync('src/estilos/comun.css', 'utf8')).toMatch(
      /:is\(\.tarjeta, \.tarjeta-seccion\) \.tabla-tarjetas-caja\s*\{[^}]*box-shadow:\s*none/)
  })
  it('.tarjeta usa el radio del panel', () => {
    expect(cuerpoDe(leer('base'), '.tarjeta')).toMatch(/border-radius:\s*var\(--radio-panel\)/)
  })
  it('la ayuda del contador de prueba pasa a dos líneas, sin puntos suspensivos', () => {
    const c = cuerpoDe(leer('contador-prueba'), '.contador-prueba-ayuda')
    expect(c).not.toMatch(/text-overflow/)
    expect(c).not.toMatch(/white-space:\s*nowrap/)
    expect(c).toMatch(/max-width:\s*28ch/)
  })
})
