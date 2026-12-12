/**
 * Contraste de los tokens de color (RNF-13) y color del acento (ADR-0026).
 *
 * Se lee tokens.css tal cual, sin cargarlo en un navegador: así la prueba
 * falla en cuanto alguien cambia un valor, sin depender de cómo se pinte.
 */
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const css = readFileSync('src/estilos/tokens.css', 'utf8')

/** Cuerpo de la primera regla `selector { … }` a partir de `desde` (sin llaves anidadas). */
function bloque(selector, desde = 0) {
  const i = css.indexOf(`${selector} {`, desde)
  if (i < 0) return null
  const fin = css.indexOf('}', i)
  return css.slice(i + selector.length + 2, fin)
}

const CLARO = bloque(':root')
const OSCURO = bloque(':root[data-tema="oscuro"]')
const desdeImpresion = css.indexOf('@media print')
const IMPRESION = desdeImpresion < 0 ? null : bloque(':root[data-tema="oscuro"]', desdeImpresion)

/** Tokens de color de un bloque: nombre -> valor. Los de medida, tipo y espacio no cuentan. */
function colores(cuerpo) {
  const mapa = {}
  for (const [, nombre, valor] of cuerpo.matchAll(/--([\w-]+):\s*([^;]+);/g)) {
    if (/#[0-9a-fA-F]{6}(?:[0-9a-fA-F]{2})?\b|rgba\(/.test(valor)) mapa[nombre] = valor.trim()
  }
  return mapa
}

function token(nombre, cuerpo = CLARO) {
  const m = cuerpo.match(new RegExp(`--${nombre}:\\s*(#[0-9a-fA-F]{6})\\b`))
  if (!m) throw new Error(`Falta el token --${nombre} con valor hexadecimal`)
  return m[1].toUpperCase()
}

function luminancia(hex) {
  const [r, g, b] = [1, 3, 5]
    .map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function contraste(a, b) {
  const [l1, l2] = [luminancia(a), luminancia(b)].sort((x, y) => y - x)
  return (l1 + 0.05) / (l2 + 0.05)
}

const texto = [
  ['sobre-acento', 'acento'],
  ['sobre-acento', 'acento-oscuro'],
  ['sobre-chrome', 'chrome'],
  ['sobre-chrome', 'avatar-fondo'], // iniciales del avatar del menú
  ['sobre-acento', 'peligro'],
  ['acento', 'tarjeta'], ['acento', 'lienzo'],
  ['acento', 'acento-sutil'], // .zona-archivo al pasar el cursor o arrastrar
  ['acento', 'aviso-fondo'], // enlaces dentro de un aviso del panel
  ['menu-texto', 'menu-fondo'], ['menu-texto', 'menu-hover'], // enlace del menú lateral blanco
  ['menu-rotulo', 'menu-fondo'], // rótulo de grupo: el gris del diseño (#AAA8B3) no llegaba
  ['menu-activo-texto', 'menu-activo'], // enlace activo del menú lateral
  ['tinta-3', 'menu-fondo'], // migas y rol del perfil sobre la barra blanca
  ['acento', 'menu-activo'],
  ['tinta', 'tarjeta'], ['tinta', 'lienzo'],
  ['tinta-2', 'tarjeta'], ['tinta-2', 'lienzo'],
  ['tinta-3', 'tarjeta'], ['tinta-3', 'lienzo'],
  ['exito', 'exito-fondo'], ['aviso', 'aviso-fondo'],
  ['peligro', 'peligro-fondo'], ['info', 'info-fondo'],
  ['neutro', 'neutro-fondo'], // estado que no es éxito, aviso ni peligro: borrador, anulada
  ['tinta-3', 'exito-fondo'], ['tinta-3', 'aviso-fondo'],
  ['tinta-3', 'peligro-fondo'], ['tinta-3', 'info-fondo'], ['tinta-3', 'borde'],
]

describe('sello del menú', () => {
  it.each([['claro', CLARO], ['oscuro', OSCURO]])('el sello es el mismo morado en el tema %s y sus barras llegan a 3:1', (_, bloque) => {
    expect(token('sello-fondo', bloque)).toBe('#6C54DF')
    expect(contraste(token('sobre-chrome', bloque), token('sello-fondo', bloque))).toBeGreaterThanOrEqual(3)
  })
})

describe('tokens del marco', () => {
  it('el marco ya no usa el menú oscuro', () => {
    expect(css).not.toMatch(/--chrome-activo:/)
  })
  it.each(['menu-fondo', 'menu-hover', 'menu-activo', 'menu-activo-texto', 'menu-texto', 'menu-rotulo', 'borde-suave'])(
    'existe --%s', (n) => { expect(token(n)).toMatch(/^#/) },
  )
})

describe('tokens de color', () => {
  it('el acento es el morado del producto', () => {
    expect(token('acento')).toBe('#6C54DF')
  })

  it.each(texto)('%s sobre %s llega a 4,5:1', (frente, fondo) => {
    expect(contraste(token(frente), token(fondo))).toBeGreaterThanOrEqual(4.5)
  })
  it.each(texto)('modo oscuro: %s sobre %s llega a 4,5:1', (frente, fondo) => {
    expect(contraste(token(frente, OSCURO), token(fondo, OSCURO))).toBeGreaterThanOrEqual(4.5)
  })

  it.each(['morado', 'verde', 'naranja', 'azul'])(
    'el tono %s: el trazo sobre su fondo llega a 3:1', (t) => {
      expect(contraste(token(`tono-${t}-trazo`), token(`tono-${t}-fondo`))).toBeGreaterThanOrEqual(3)
    },
  )

  it.each(['morado', 'verde', 'naranja', 'azul'])(
    'modo oscuro: el trazo del tono %s sobre su fondo llega a 3:1', (t) => {
      expect(contraste(token(`tono-${t}-trazo`, OSCURO), token(`tono-${t}-fondo`, OSCURO))).toBeGreaterThanOrEqual(3)
    },
  )

  it.each(['tarjeta', 'lienzo'])('modo oscuro: el borde de un control llega a 3:1 sobre %s', (fondo) => {
    expect(contraste(token('borde-control', OSCURO), token(fondo, OSCURO))).toBeGreaterThanOrEqual(3)
  })

  it.each(['tarjeta', 'lienzo'])('el borde de un control llega a 3:1 sobre %s', (fondo) => {
    expect(contraste(token('borde-control'), token(fondo))).toBeGreaterThanOrEqual(3)
  })
})

describe('tokens de las gráficas', () => {
  it.each([['claro', CLARO, '#6C54DF2E'], ['oscuro', OSCURO, '#A594FF33'], ['impresión', IMPRESION, '#6C54DF2E']])(
    'el relleno del área existe en el tema %s', (_, cuerpo, valor) => {
      expect(cuerpo).toMatch(new RegExp(`--grafica-area:\\s*${valor}\\s*;`, 'i'))
    },
  )
  it.each(['acento', 'tono-naranja-trazo', 'neutro'])('%s llega a 3:1 sobre la tarjeta, en claro y en oscuro', (n) => {
    expect(contraste(token(n), token('tarjeta'))).toBeGreaterThanOrEqual(3)
    expect(contraste(token(n, OSCURO), token('tarjeta', OSCURO))).toBeGreaterThanOrEqual(3)
  })
})

describe('modo oscuro (R13)', () => {
  it('existe el bloque :root[data-tema="oscuro"] y declara color-scheme', () => {
    expect(OSCURO).not.toBeNull()
    expect(OSCURO).toMatch(/color-scheme:\s*dark/)
    expect(CLARO).toMatch(/color-scheme:\s*light/)
  })

  it('define los mismos tokens de color que :root, ni uno más ni uno menos', () => {
    expect(Object.keys(colores(OSCURO)).sort()).toEqual(Object.keys(colores(CLARO)).sort())
  })

  it('el modo oscuro cambia de verdad cada color de superficie y de texto', () => {
    const claro = colores(CLARO)
    const oscuro = colores(OSCURO)
    for (const n of ['lienzo', 'tarjeta', 'tinta', 'tinta-2', 'tinta-3', 'borde', 'menu-fondo', 'acento', 'sobre-acento']) {
      expect(oscuro[n], n).not.toBe(claro[n])
    }
  })

  it('en oscuro el lienzo es más oscuro que la tarjeta y la tinta es clara', () => {
    expect(luminancia(token('lienzo', OSCURO))).toBeLessThan(luminancia(token('tarjeta', OSCURO)))
    expect(luminancia(token('tinta', OSCURO))).toBeGreaterThan(0.5)
  })

  it('el trazo del tono morado es el acento en cada tema', () => {
    expect(token('tono-morado-trazo', OSCURO)).toBe(token('acento', OSCURO))
    expect(token('tono-morado-trazo')).toBe(token('acento'))
  })

  it('al imprimir se fuerzan los valores claros de todos los tokens de color', () => {
    expect(IMPRESION, 'falta @media print con :root[data-tema="oscuro"]').not.toBeNull()
    expect(colores(IMPRESION)).toEqual(colores(CLARO))
    expect(IMPRESION).toMatch(/color-scheme:\s*light/)
  })
})
