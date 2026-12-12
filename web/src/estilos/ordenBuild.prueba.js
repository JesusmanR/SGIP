/**
 * Comprobación que corre tras `vite build` (npm run build): la primera hoja que enlaza index.html es
 * la de `estilos-*` (base.css + comun.css) y, dentro de ella, base va antes que comun. Así se protege
 * el orden real del build, no solo los imports de main.jsx.
 */
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'
import { comprobarOrdenEstilos } from '../../scripts/ordenEstilos.js'

const BASE = '.casilla input:focus-visible{outline:2px solid var(--acento)}'
const COMUN = '.encabezado-pagina{display:flex}'
const html = (...hojas) => `<head>${hojas.map((h) => `<link rel="stylesheet" crossorigin href="/assets/${h}">`).join('\n')}</head>`

describe('comprobarOrdenEstilos', () => {
  it('pasa si la primera hoja es estilos-* y base va antes que comun', () => {
    const css = { 'estilos-a1.css': BASE + COMUN, 'index-b2.css': '.armazon{}' }
    expect(comprobarOrdenEstilos(html('estilos-a1.css', 'index-b2.css'), (n) => css[n])).toEqual([])
  })

  it('falla si la primera hoja no es estilos-*', () => {
    const css = { 'useDatos-x.css': COMUN, 'index-b2.css': BASE }
    const errores = comprobarOrdenEstilos(html('useDatos-x.css', 'index-b2.css'), (n) => css[n])
    expect(errores.join(' ')).toMatch(/primera hoja.*useDatos-x\.css/)
  })

  it('falla si dentro de estilos-* comun va antes que base', () => {
    const css = { 'estilos-a1.css': COMUN + BASE }
    expect(comprobarOrdenEstilos(html('estilos-a1.css'), (n) => css[n]).join(' ')).toMatch(/base.*después.*comun/)
  })

  it('falla si a estilos-* le falta base o comun', () => {
    const css = { 'estilos-a1.css': BASE }
    expect(comprobarOrdenEstilos(html('estilos-a1.css'), (n) => css[n]).join(' ')).toMatch(/comun/)
  })

  it('falla si index.html no enlaza ninguna hoja', () => {
    expect(comprobarOrdenEstilos('<head></head>', () => '')).not.toEqual([])
  })
})

describe('npm run build la ejecuta', () => {
  it('el script build corre la comprobación después de vite build', () => {
    const { scripts } = JSON.parse(readFileSync('package.json', 'utf8'))
    expect(scripts.build).toMatch(/^vite build && node scripts\/comprobar-orden-estilos\.js$/)
  })
})
