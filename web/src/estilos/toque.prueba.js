/**
 * Objetivos táctiles de 44 px (criterio del proyecto): en el celular y con puntero táctil todo botón,
 * campo y enlace aislado llega a `--toque-minimo`. Con ratón en escritorio, los botones de fila de
 * una tabla pueden ser compactos. Una sola regla en comun.css, sin copias por sección.
 */
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const leer = (nombre) => readFileSync(`src/estilos/${nombre}.css`, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
const comun = leer('comun')

/** El cuerpo de la primera @media con esa condición (bloques de un nivel de anidamiento). */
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
  return new RegExp(`(?:^|[}\\n,])\\s*(?:[^{}]*,\\s*)?${esc}\\s*(?:,[^{}]*)?\\{([^}]*)\\}`).exec(css)?.[1]
}
const fuera = (css) => css.replace(/@media[^{]*\{(?:[^{}]*\{[^}]*\})*\s*\}/g, '')

describe('botones de fila de .tabla-tarjetas', () => {
  it('miden 44 px por omisión', () => {
    expect(cuerpoDe(fuera(comun), '.tabla-tarjetas .boton')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })

  it('son compactos solo con ratón y en escritorio', () => {
    const cuerpo = media(comun, '(pointer: fine) and (min-width: 48.01rem)')
    expect(cuerpo, 'falta la @media compacta').toBeDefined()
    // (0,2,1): gana a `.seccion-caja .boton` (0,2,0), que Clientes también lleva y lo dejaba en 44 px;
    // los `.menudo` de la caja (`.seccion-caja .boton.menudo`, 0,3,0) siguen en 44 px.
    expect(cuerpoDe(cuerpo, '.tabla-tarjetas td .boton')).toMatch(/min-height:\s*var\(--alto-control\)/)
  })

  it('el «Editar» del Catálogo conserva su tamaño de letra', () => {
    expect(leer('catalogo')).toMatch(/\.seccion-catalogo \.tabla-tarjetas \.boton\s*\{[^}]*font-size:\s*var\(--t-cuerpo\)/)
  })

  // Una copia es cualquier regla de botón de fila (`.tabla-tarjetas .boton`, `td .boton…`) que fije su alto.
  it.each(['clientes', 'catalogo', 'usuarios', 'plataforma-empresas', 'plataforma-tributario'])(
    '%s.css no lleva su copia', (hoja) => {
      const copias = [...leer(hoja).matchAll(/([^{}]*)\{([^{}]*)\}/g)]
        .filter(([, sel, cuerpo]) => /(\.tabla-tarjetas|td) \.boton/.test(sel) && /min-height/.test(cuerpo))
        .map(([, sel]) => sel.trim())
      expect(copias).toEqual([])
    })
})

describe('en el celular o con puntero táctil', () => {
  const cuerpo = media(comun, '(max-width: 48rem), (pointer: coarse)')

  it.each(['.boton', '.enlace-boton', '.campo input', '.campo select'])('%s llega a 44 px', (selector) => {
    expect(cuerpo, 'falta la @media táctil').toBeDefined()
    expect(cuerpoDe(cuerpo, selector)).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })

  it('va después de .enlace-boton, que fija 32 px con la misma especificidad', () => {
    expect(comun.indexOf('@media (max-width: 48rem), (pointer: coarse)')).toBeGreaterThan(comun.indexOf('.enlace-boton {'))
  })

  it('los enlaces aislados (en filas de tabla o solos en una tarjeta de sección) llegan a 44 px', () => {
    expect(cuerpoDe(cuerpo, '.tabla-tarjetas a:not(.boton)')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
    expect(cuerpoDe(cuerpo, '.tarjeta-seccion > a:not(.boton)')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })

  // «Ver todas» del Panel va en las acciones de la cabecera de su tarjeta: medía 21 px a 390 px.
  it('los enlaces de las acciones de una tarjeta de sección también llegan a 44 px', () => {
    expect(cuerpoDe(cuerpo, '.tarjeta-seccion-acciones a:not(.boton)')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })
})

describe('«Limpiar» de la barra de filtros', () => {
  it('es un objetivo de 44 px, no un enlace con relleno abajo', () => {
    expect(cuerpoDe(comun, '.barra-filtros .enlace')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })
})
