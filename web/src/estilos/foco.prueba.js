/**
 * El foco se ve (WCAG 2.4.7 y 1.4.11): el contorno es del acento (más de 3:1 sobre blanco), no del
 * halo claro `--acento-sutil` (1,1:1), salvo donde además el borde del control pasa al acento.
 * Y el foco que se pone por código (títulos de tarjeta, regiones, avisos) tiene una sola regla.
 */
import { readdirSync, readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const leer = (nombre) => readFileSync(`src/estilos/${nombre}.css`, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
const escapar = (s) => s.replace(/[.:()[\]"=*+]/g, '\\$&')
const regla = (hoja, selector) => new RegExp(`(?:^|[}\\n])\\s*${escapar(selector)}\\s*\\{([^}]*)\\}`).exec(leer(hoja))?.[1]

describe('contorno de foco con el acento donde el borde no cambia', () => {
  it.each([
    ['base', '.casilla input:focus-visible'],
    ['catalogo', '.catalogo-vista-opcion:focus-visible'],
    // Un campo con error conserva su borde rojo al enfocarse, y el registro lleva el foco justo ahí.
    ['acceso', '.acceso .campo input[aria-invalid="true"]:focus-visible'],
  ])('%s: %s', (hoja, selector) => {
    const cuerpo = regla(hoja, selector)
    expect(cuerpo, `falta ${selector}`).toBeDefined()
    expect(cuerpo).toMatch(/outline:\s*[23]px solid var\(--acento\)/)
    expect(cuerpo).not.toMatch(/acento-sutil/)
  })

  it('el conmutador recorta su contorno hacia dentro (la caja tiene overflow: hidden)', () => {
    expect(regla('catalogo', '.catalogo-vista-opcion:focus-visible')).toMatch(/outline-offset:\s*-\d+px/)
  })

  it('sobre la opción elegida (fondo de acento) el contorno es del color que va sobre el acento', () => {
    expect(regla('catalogo', '.catalogo-vista-opcion[aria-pressed="true"]:focus-visible'))
      .toMatch(/outline-color:\s*var\(--sobre-acento\)/)
  })

  it('compras no pinta el foco con el halo claro en títulos y subtítulos', () => {
    const compras = leer('compras')
    expect(compras).not.toMatch(/subtitulo-seccion:focus-visible/)
    expect(compras).not.toMatch(/\.tarjeta-seccion-titulo:focus-visible/)
  })
})

describe('un solo anillo para el foco que se pone por código', () => {
  it('comun.css lo da a todo lo que tiene tabindex="-1", con especificidad mínima', () => {
    const cuerpo = regla('comun', ':where([tabindex="-1"]):focus-visible')
    expect(cuerpo, 'falta la regla común').toBeDefined()
    expect(cuerpo).toMatch(/outline:\s*2px solid var\(--acento\)/)
  })

  it.each([
    ['compras', /\[tabindex="-1"\]:focus-visible/],
    ['impuestos', /\[tabindex="-1"\]:focus-visible/],
    ['inventario', /\.titulo-paso:focus-visible/],
    ['importacion', /\.importacion-titulo-paso:focus-visible/],
    ['plataforma-empresas', /\.tarjeta-seccion:focus-visible/],
  ])('%s.css no lleva su copia', (hoja, patron) => {
    expect(leer(hoja)).not.toMatch(patron)
  })

  // Un contenedor de página (ListaReglas, DetalleUsuario, DetalleCotizacion) recibe el foco para que el
  // lector empiece desde arriba, pero un anillo alrededor de toda la página no ayuda: como .armazon-contenido.
  it('los contenedores de página reciben el foco sin anillo, con una sola regla', () => {
    expect(regla('comun', '.contenido:focus')).toMatch(/outline:\s*none/)
    expect(leer('cotizaciones')).not.toMatch(/\.seccion-cotizaciones:focus-visible/)
  })

  // Tras «Instalar SGIP» el foco pasa al propio menú lateral (MenuLateral.jsx): un anillo alrededor de toda
  // la columna no ayuda, como en .armazon-contenido.
  it('el menú lateral recibe el foco sin anillo', () => {
    expect(regla('armazon', '.menu-lateral:focus')).toMatch(/outline:\s*none/)
  })

  it('el aviso enfocable no repite el anillo común; solo da la forma redondeada del contorno', () => {
    expect(leer('comun')).not.toMatch(/\.aviso-foco:focus-visible/)
    expect(regla('comun', '.aviso-foco')).toMatch(/border-radius/)
  })

  it('ninguna hoja de pantalla vuelve a declarar el anillo de [tabindex="-1"]', () => {
    const hojas = readdirSync('src/estilos').filter((f) => f.endsWith('.css') && f !== 'comun.css')
    for (const h of hojas) expect(leer(h.replace('.css', '')), h).not.toMatch(/\[tabindex="-1"\]:focus-visible/)
  })
})
