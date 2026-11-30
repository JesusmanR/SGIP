/**
 * Piezas que usuarios y plataforma-empresas copiaban: la ficha con avatar grande y la lista de datos
 * con rótulos de 8rem, y los botones de la cabecera de una tarjeta de sección a 44 px. Viven en
 * comun.css; las hojas de sección no las repiten.
 */
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const leer = (nombre) => readFileSync(`src/estilos/${nombre}.css`, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
const comun = leer('comun')
const cuerpo = (css, selector) =>
  new RegExp(`(?:^|[}\\n])\\s*${selector.replace(/[.:()[\]>]/g, '\\$&')}\\s*\\{([^}]*)\\}`).exec(css)?.[1]
const celular = (css) => [...css.matchAll(/@media \(max-width: 48rem\)\s*\{((?:[^{}]*\{[^}]*\})*)\s*\}/g)].map((m) => m[1]).join('\n')

describe('ficha común', () => {
  it('avatar grande de 48 px al lado de los datos', () => {
    expect(cuerpo(comun, '.ficha')).toMatch(/display:\s*flex/)
    expect(cuerpo(comun, '.ficha > .avatar')).toMatch(/width:\s*48px/)
  })

  it('datos con rótulos de 8rem que en el celular pasan a una columna', () => {
    expect(cuerpo(comun, '.ficha-datos > div')).toMatch(/grid-template-columns:\s*8rem 1fr/)
    expect(cuerpo(celular(comun), '.ficha-datos > div')).toMatch(/grid-template-columns:\s*1fr/)
  })

  it('en el celular el avatar grande se esconde', () => {
    expect(cuerpo(celular(comun), '.ficha > .avatar')).toMatch(/display:\s*none/)
  })

  it('proveedores, que aún tiene su propia ficha, también lo esconde en el celular', () => {
    expect(celular(leer('proveedores'))).toMatch(/\.proveedor-ficha \.avatar\s*\{[^}]*display:\s*none/)
  })

  it('los botones de la cabecera de una tarjeta de sección miden 44 px', () => {
    expect(cuerpo(comun, '.tarjeta-seccion-acciones .boton')).toMatch(/min-height:\s*var\(--toque-minimo\)/)
  })

  it.each(['usuarios', 'plataforma-empresas'])('%s.css no repite la ficha, el avatar grande ni los botones de cabecera', (hoja) => {
    const css = leer(hoja)
    expect(css).not.toMatch(/-ficha/)
    expect(css).not.toMatch(/\.avatar\s*\{[^}]*48px/)
    expect(css).not.toMatch(/\.tarjeta-seccion-acciones \.boton/)
  })
})
