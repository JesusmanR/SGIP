/**
 * Los términos y la política de datos: lo que la persona acepta al registrarse. La versión que se muestra
 * tiene que ser la que el servidor guarda, y los datos del responsable no se inventan.
 */
import { readFileSync } from 'node:fs'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'

import Terminos from './Terminos.jsx'
import { TERMINOS } from './terminos.js'

const pintar = () => render(<MemoryRouter><Terminos /></MemoryRouter>)
const todoElTexto = () => TERMINOS.secciones.flatMap((s) => [s.titulo, ...s.parrafos]).join('\n')

describe('la marca', () => {
  it('lleva la marca: la «S» de SGIP, decorativa, con el nombre a la vista', () => {
    const { container } = pintar()
    const s = container.querySelector('img[src="/marca/sgip-s.svg"]')
    expect(s).toHaveAttribute('alt', '')
    expect(within(s.closest('.marca-sgip')).getByText('SGIP')).toBeVisible()
  })
})

describe('la versión', () => {
  it('es la misma que el servidor guarda al aceptar', () => {
    const java = readFileSync(
      '../backend/src/main/java/co/com/bspstore/sgip/logica/registro/TerminosDelServicio.java', 'utf8')
    expect(java.match(/VERSION = "([^"]+)"/)?.[1]).toBe(TERMINOS.version)
  })

  it('se lee en la página, con su fecha escrita', () => {
    pintar()
    expect(screen.getByText(/Versión 2026-12-21/)).toHaveTextContent('21 de diciembre de 2026')
  })
})

describe('el responsable', () => {
  const vacio = { ...TERMINOS.responsable }
  afterEach(() => { Object.assign(TERMINOS.responsable, vacio) })

  it('no se inventa: donde falta un dato se lee «Por completar antes de publicar»', () => {
    expect(TERMINOS.responsable).toEqual({ nombre: null, documento: null, correo: null })
    pintar()
    expect(screen.getAllByText('Por completar antes de publicar')).toHaveLength(3)
  })

  it('un dato que ya está se muestra en su sitio y los demás siguen por completar', () => {
    TERMINOS.responsable.correo = 'datos@ejemplo.co'
    pintar()
    expect(screen.getByText('Correo').nextElementSibling).toHaveTextContent('datos@ejemplo.co')
    expect(screen.getAllByText('Por completar antes de publicar')).toHaveLength(2)
  })
})

describe('la página', () => {
  it('tiene un solo h1, un h2 por sección con sus párrafos y su propio título de pestaña', () => {
    const { unmount } = pintar()
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Términos de uso y política de datos')
    for (const { titulo, parrafos } of TERMINOS.secciones) {
      const seccion = screen.getByRole('region', { name: titulo })
      expect(within(seccion).getByRole('heading', { level: 2, name: titulo })).toBeInTheDocument()
      for (const p of parrafos) expect(within(seccion).getByText(p)).toBeInTheDocument()
    }
    expect(document.title).toBe('Términos y política de datos · SGIP')
    unmount()
    expect(document.title).toBe('SGIP')
  })

  it('permite volver al inicio', () => {
    pintar()
    expect(screen.getByRole('link', { name: 'Ir al inicio de SGIP' })).toHaveAttribute('href', '/')
  })

  it('cubre los cinco puntos: la prueba, el uso, los datos, los derechos y los datos de los clientes', () => {
    const texto = todoElTexto()
    expect(texto).toMatch(/30 días/)
    expect(texto).toMatch(/no puedes/i)
    expect(texto).toMatch(/guardamos/i)
    expect(texto).toMatch(/Ley 1581 de 2012/)
    expect(texto).toMatch(/Superintendencia de Industria y Comercio/)
    expect(texto).toMatch(/datos de tus (propios )?clientes/i)
  })

  it('dice los plazos de la ley con su tope, en días hábiles', () => {
    expect(todoElTexto()).toContain('La ley da hasta 10 días hábiles para responder una consulta y hasta 15 días hábiles '
      + 'para un reclamo. Si no alcanzamos, te avisamos el motivo y la nueva fecha, que no puede pasar de 5 días hábiles '
      + 'más para una consulta ni de 8 para un reclamo.')
  })

  it('no promete más consultas gratis de las que da la ley', () => {
    expect(todoElTexto()).toContain('Puedes consultarlos gratis al menos una vez al mes.')
    expect(todoElTexto()).not.toMatch(/no tiene costo/)
  })

  it('dice todo lo que se guarda: lo opcional del negocio y el navegador, solo cuando se abre una sesión', () => {
    expect(todoElTexto()).toContain('y, si los agregas, el nombre comercial, la dirección y el logo')
    expect(todoElTexto()).toContain('intenta registrarse o recupera su contraseña, guardamos el correo, la fecha y la dirección de internet (IP)')
    expect(todoElTexto()).toContain('Cuando se abre una sesión, al entrar o al crear la cuenta, guardamos también qué navegador y qué tipo de equipo se usó.')
  })

  it('no promete disponibilidad ni soporte', () => {
    expect(todoElTexto()).not.toMatch(/99[.,]|24\/7|24 horas|siempre disponible|garantiza|sin interrupciones/i)
  })
})
