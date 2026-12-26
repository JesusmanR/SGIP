/**
 * La landing pública: lo que ve quien abre SGIP sin sesión. Se comprueba la
 * estructura que importa para entrar (un solo h1, adónde lleva cada botón),
 * los planes leídos de `planes.js` y que el video nunca rompe la página.
 */
import { readFileSync } from 'node:fs'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'

import Landing from './Landing.jsx'
import { PLANES } from './planes.js'

function pintar() {
  return render(<MemoryRouter><Landing /></MemoryRouter>)
}

afterEach(() => {
  document.documentElement.removeAttribute('data-tema')
  document.documentElement.style.colorScheme = ''
  localStorage.removeItem('sgip.tema')
  vi.unstubAllGlobals()
})

const CELULAR = '(max-width: 60rem)'

/** Un `matchMedia` de mentira: jsdom no lo trae. `cambiar(valor)` avisa como al girar o redimensionar. */
function simularAncho(enCelular) {
  const oyentes = new Set()
  let coincide = enCelular
  vi.stubGlobal('matchMedia', (consulta) => ({
    get matches() { return consulta === CELULAR && coincide },
    addEventListener: (_, f) => oyentes.add(f),
    removeEventListener: (_, f) => oyentes.delete(f),
  }))
  return (valor) => act(() => { coincide = valor; for (const f of oyentes) f() })
}

/** Si `a` va antes que `b` en el HTML, que es el orden en que los recorre Tab. */
const vaAntes = (a, b) => Boolean(a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING)

describe('landing: estructura', () => {
  it('tiene un solo h1, el de la portada', () => {
    pintar()
    const titulos = screen.getAllByRole('heading', { level: 1 })
    expect(titulos).toHaveLength(1)
    expect(titulos[0]).toHaveTextContent('Tu inventario en orden.')
    expect(titulos[0]).toHaveTextContent('Tu negocio creciendo.')
  })

  it('existen las anclas del menú: beneficios, video y planes', () => {
    const { container } = pintar()
    for (const id of ['beneficios', 'video', 'planes']) {
      expect(container.querySelector(`#${id}`), id).not.toBeNull()
    }
  })

  it('el menú superior apunta a las anclas', () => {
    pintar()
    const menu = screen.getByRole('navigation', { name: 'Principal' })
    expect(within(menu).getByRole('link', { name: 'Producto' })).toHaveAttribute('href', '#beneficios')
    expect(within(menu).getByRole('link', { name: 'Cómo funciona' })).toHaveAttribute('href', '#video')
    expect(within(menu).getByRole('link', { name: 'Planes' })).toHaveAttribute('href', '#planes')
  })

  it('el botón «Menú» abre y cierra el menú del celular', () => {
    pintar()
    const boton = screen.getByRole('button', { name: 'Menú' })
    expect(boton).toHaveAttribute('aria-expanded', 'false')
    fireEvent.click(boton)
    expect(boton).toHaveAttribute('aria-expanded', 'true')
    fireEvent.click(screen.getByRole('navigation', { name: 'Principal' }).querySelector('a[href="#planes"]'))
    expect(boton).toHaveAttribute('aria-expanded', 'false')
  })

  it('Escape cierra el menú y devuelve el foco al botón «Menú»', () => {
    pintar()
    const boton = screen.getByRole('button', { name: 'Menú' })
    fireEvent.click(boton)
    screen.getByRole('navigation', { name: 'Principal' }).querySelector('a[href="#video"]').focus()
    fireEvent.keyDown(document, { key: 'Escape' })
    expect(boton).toHaveAttribute('aria-expanded', 'false')
    expect(boton).toHaveFocus()
  })
})

describe('landing: adónde lleva cada botón', () => {
  it('«Iniciar sesión» lleva a /acceso', () => {
    pintar()
    const enlaces = screen.getAllByRole('link', { name: 'Iniciar sesión' })
    expect(enlaces.length).toBeGreaterThan(0)
    for (const enlace of enlaces) expect(enlace).toHaveAttribute('href', '/acceso')
  })

  it('todos los «Comenzar gratis» llevan a /registro', () => {
    pintar()
    const enlaces = screen.getAllByRole('link', { name: /^Comenzar gratis/ })
    // Encabezado, portada, tres planes y llamado final.
    expect(enlaces.length).toBeGreaterThanOrEqual(6)
    for (const enlace of enlaces) expect(enlace).toHaveAttribute('href', '/registro')
  })

  it('el pie enlaza los términos y la política de datos', () => {
    pintar()
    const pie = screen.getByRole('navigation', { name: 'Pie de página' })
    expect(within(pie).getByRole('link', { name: 'Términos y política de datos' })).toHaveAttribute('href', '/terminos')
  })

  it('«Ver cómo funciona» baja al video', () => {
    pintar()
    expect(screen.getByRole('link', { name: 'Ver cómo funciona' })).toHaveAttribute('href', '#video')
  })
})

describe('landing: planes', () => {
  it('pinta las tres tarjetas con su precio', () => {
    pintar()
    const tarjetas = screen.getAllByRole('article', { name: /^Plan / })
    expect(tarjetas).toHaveLength(3)
    expect(within(tarjetas[0]).getByText('$ 39.900')).toBeInTheDocument()
    expect(within(tarjetas[1]).getByText('$ 89.900')).toBeInTheDocument()
    expect(within(tarjetas[2]).getByText('$ 179.900')).toBeInTheDocument()
  })

  it('«MÁS ELEGIDO» aparece una sola vez, en Crece', () => {
    pintar()
    expect(screen.getAllByText('MÁS ELEGIDO')).toHaveLength(1)
    const crece = screen.getByRole('article', { name: 'Plan Crece' })
    expect(within(crece).getByText('MÁS ELEGIDO')).toBeInTheDocument()
  })

  it('cada tarjeta lista sus características', () => {
    pintar()
    for (const plan of PLANES) {
      const tarjeta = screen.getByRole('article', { name: `Plan ${plan.nombre}` })
      for (const c of plan.caracteristicas) expect(within(tarjeta).getByText(c)).toBeInTheDocument()
    }
  })
})

describe('planes.js', () => {
  it('trae Emprende, Crece y Pro con sus precios en pesos, y solo Crece destacado', () => {
    expect(PLANES.map((p) => [p.nombre, p.precio, Boolean(p.destacado)])).toEqual([
      ['Emprende', 39900, false],
      ['Crece', 89900, true],
      ['Pro', 179900, false],
    ])
  })
})

describe('landing: video', () => {
  it('no se reproduce solo y no descarga nada hasta que lo piden', () => {
    const { container } = pintar()
    const video = container.querySelector('video')
    expect(video).not.toBeNull()
    expect(video).toHaveAttribute('preload', 'none')
    expect(video).toHaveAttribute('controls')
    expect(video).toHaveAttribute('poster')
    expect(video.hasAttribute('autoplay')).toBe(false)
    expect(video).toHaveAttribute('src', '/media/sgip-demo.mp4')
    const pista = video.querySelector('track')
    expect(pista).toHaveAttribute('kind', 'captions')
    expect(pista).toHaveAttribute('srclang', 'es')
  })

  it('si el archivo no carga, avisa que estará pronto sin romper la página', () => {
    const { container } = pintar()
    fireEvent.error(container.querySelector('video'))
    expect(screen.getByText('El video estará disponible muy pronto.')).toBeInTheDocument()
    expect(container.querySelector('video')).toBeNull()
    expect(screen.getByRole('heading', { level: 1 })).toBeInTheDocument()
  })

  it('la región que anuncia el aviso existe desde el principio, vacía, y el aviso entra en ella', () => {
    const { container } = pintar()
    const region = container.querySelector('#video [role="status"]')
    expect(region).not.toBeNull()
    expect(region).toHaveTextContent('')
    fireEvent.error(container.querySelector('video'))
    expect(container.querySelector('#video [role="status"]')).toBe(region)
    expect(region).toHaveTextContent('El video estará disponible muy pronto.')
  })

  it('si el video tenía el foco, el foco pasa al aviso y no se pierde', () => {
    const { container } = pintar()
    const video = container.querySelector('video')
    video.setAttribute('tabindex', '0')
    video.focus()
    expect(video).toHaveFocus()
    fireEvent.error(video)
    expect(screen.getByText('El video estará disponible muy pronto.')).toHaveFocus()
  })

  it('el póster sigue al tema: claro en claro y oscuro en oscuro', () => {
    const { container, unmount } = pintar()
    expect(container.querySelector('video')).toHaveAttribute('poster', '/landing/panel-claro.png')
    unmount()
    document.documentElement.setAttribute('data-tema', 'oscuro')
    const oscuro = pintar()
    expect(oscuro.container.querySelector('video')).toHaveAttribute('poster', '/landing/panel-oscuro.png')
  })
})

describe('landing: marca', () => {
  it('la cabecera y el pie llevan la «S» de SGIP, decorativa, junto al nombre, y suben al inicio', () => {
    const { container } = pintar()
    for (const sitio of [screen.getByRole('banner'), screen.getByRole('contentinfo')]) {
      const enlace = within(sitio).getByRole('link', { name: 'SGIP, ir a la página principal' })
      expect(enlace).toHaveAttribute('href', '#inicio')
      expect(enlace).toHaveClass('marca-sgip', 'marca-sgip--landing')
      const s = enlace.querySelector('img[src="/marca/sgip-s.svg"]')
      expect(s).toHaveAttribute('alt', '')
      expect(within(enlace).getByText('SGIP')).toBeVisible()
    }
    expect(container.querySelector('#inicio')).not.toBeNull()
    expect(container.querySelector('a a')).toBeNull()
    expect(container.querySelector('.landing-marca-sello')).toBeNull()
  })

  it('landing.css ya no dibuja el sello: solo da la letra del nombre', () => {
    const css = readFileSync('src/estilos/landing.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
    expect(css).not.toMatch(/landing-marca/)
    expect(css).toMatch(/\.marca-sgip--landing\s*\{[^}]*font:\s*800 21px/)
  })
})

describe('landing: captura de la portada', () => {
  it('en claro muestra el panel claro, con medidas y texto alternativo', () => {
    pintar()
    const captura = screen.getByRole('img', { name: /panel de SGIP/i })
    expect(captura).toHaveAttribute('src', '/landing/panel-claro.png')
    expect(captura).toHaveAttribute('width')
    expect(captura).toHaveAttribute('height')
  })

  it('en oscuro muestra el panel oscuro', () => {
    document.documentElement.setAttribute('data-tema', 'oscuro')
    pintar()
    expect(screen.getByRole('img', { name: /panel de SGIP/i })).toHaveAttribute('src', '/landing/panel-oscuro.png')
  })
})

describe('landing: botón de tema', () => {
  const css = () => readFileSync('src/estilos/landing.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')

  it('la cabecera tiene el botón de tema y alterna el modo; las capturas cambian al momento', async () => {
    const { container } = pintar()
    const captura = screen.getByRole('img', { name: /panel de SGIP/i })
    const video = container.querySelector('video')
    fireEvent.click(within(screen.getByRole('banner')).getByRole('button', { name: 'Activar modo oscuro' }))
    expect(document.documentElement).toHaveAttribute('data-tema', 'oscuro')
    expect(localStorage.getItem('sgip.tema')).toBe('oscuro')
    await waitFor(() => expect(captura).toHaveAttribute('src', '/landing/panel-oscuro.png'))
    expect(video).toHaveAttribute('poster', '/landing/panel-oscuro.png')
    fireEvent.click(screen.getByRole('button', { name: 'Activar modo claro' }))
    await waitFor(() => expect(captura).toHaveAttribute('src', '/landing/panel-claro.png'))
    expect(video).toHaveAttribute('poster', '/landing/panel-claro.png')
  })

  it('hay un solo botón, fuera del menú plegable (se ve sin abrirlo) y después de él', () => {
    const { container } = pintar()
    const botones = screen.getAllByRole('button', { name: /^Activar modo/ })
    expect(botones).toHaveLength(1)
    const menu = container.querySelector('#landing-menu')
    expect(menu).not.toContainElement(botones[0])
    expect(vaAntes(menu, botones[0])).toBe(true)
  })

  it('en el celular va en el HTML antes de «Menú», como se ve; al ensanchar vuelve al final', () => {
    const cambiar = simularAncho(true)
    const { container } = pintar()
    const tema = () => screen.getByRole('button', { name: /^Activar modo/ })
    const menu = screen.getByRole('button', { name: 'Menú' })
    expect(screen.getAllByRole('button', { name: /^Activar modo/ })).toHaveLength(1)
    expect(vaAntes(tema(), menu)).toBe(true)
    cambiar(false)
    expect(screen.getAllByRole('button', { name: /^Activar modo/ })).toHaveLength(1)
    expect(vaAntes(container.querySelector('#landing-menu'), tema())).toBe(true)
  })

  it('la landing importa la hoja del botón sin depender de la aplicación', () => {
    expect(readFileSync('src/landing/Landing.jsx', 'utf8')).toMatch(/import '\.\.\/estilos\/armazon\.css'/)
  })

  it('en el celular el botón de tema y «Menú» quedan a la derecha, sin reordenarlos por CSS', () => {
    const hoja = css()
    const movil = hoja.slice(hoja.indexOf('@media (max-width: 60rem)'), hoja.indexOf('@media (max-width: 48rem)'))
    expect(movil).toMatch(/\.landing-cabecera \.boton-tema\s*\{[^}]*margin-left:\s*auto/)
    expect(hoja).not.toMatch(/[\s;{]order:/)
    expect(movil).not.toMatch(/\.landing-boton-menu\s*\{[^}]*margin-left:\s*auto/)
  })
})
