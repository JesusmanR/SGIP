/**
 * Piezas que usuarios y plataforma-empresas copiaban: la ficha con avatar grande y la lista de datos
 * con rótulos de 8rem, y los botones de la cabecera de una tarjeta de sección a 44 px. Viven en
 * comun.css; las hojas de sección no las repiten.
 */
import { readdirSync, readFileSync } from 'node:fs'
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

  // Proveedores ya usa la ficha común: su avatar grande se esconde en el celular por la regla de comun.css.
  it('proveedores ya no lleva su propia ficha ni su avatar grande: usa la común', () => {
    const css = leer('proveedores')
    expect(css).not.toMatch(/\.proveedor-ficha/)
    expect(css).not.toMatch(/\.avatar\s*\{/)
    expect(readFileSync('src/paginas/proveedores/DetalleProveedor.jsx', 'utf8')).toMatch(/className="ficha"/)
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

describe('nombre con avatar común', () => {
  it('comun.css lo define una vez, con el enlace que se parte si es largo', () => {
    expect(cuerpo(comun, '.nombre-con-avatar')).toMatch(/display:\s*inline-flex/)
    expect(cuerpo(comun, '.nombre-con-avatar a')).toMatch(/overflow-wrap:\s*anywhere/)
  })

  it.each([
    ['usuarios', /\.usuarios-nombre/],
    ['plataforma-empresas', /\.empresas-nombre|\.empresas-estados/],
    ['proveedores', /\.proveedor-nombre/],
  ])('%s.css no lleva su copia (ni clases sin uso)', (hoja, patron) => {
    expect(leer(hoja)).not.toMatch(patron)
  })

  it('ningún JSX usa los nombres viejos', () => {
    const usos = []
    const recorrer = (dir) => {
      for (const e of readdirSync(dir, { withFileTypes: true })) {
        const ruta = `${dir}/${e.name}`
        if (e.isDirectory()) recorrer(ruta)
        else if (/\.jsx$/.test(e.name) && !/prueba/.test(e.name)
          && /(usuarios-nombre|empresas-nombre|proveedor-nombre|proveedor-ficha|usuarios-ficha|empresas-ficha)/.test(readFileSync(ruta, 'utf8'))) usos.push(ruta)
      }
    }
    recorrer('src')
    expect(usos).toEqual([])
  })
})

describe('datos fijos de una regla de precio', () => {
  it('usan la lista de datos común y precios.css solo conserva su margen', () => {
    expect(readFileSync('src/paginas/precios/FormularioRegla.jsx', 'utf8')).toMatch(/className="ficha-datos precios-datos-fijos"/)
    const precios = leer('precios')
    expect(precios).not.toMatch(/\.precios-datos-fijos (>|dt|dd)/)
  })
})
