/**
 * La landing pública: lo que ve quien abre SGIP sin sesión. Se comprueba la
 * estructura que importa para entrar (un solo h1, adónde lleva cada botón),
 * los planes leídos de `planes.js` y que el video nunca rompe la página.
 */
import { readFileSync } from 'node:fs'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'

import Landing from './Landing.jsx'
import { PLANES } from './planes.js'

function pintar() {
  return render(<MemoryRouter><Landing /></MemoryRouter>)
}

afterEach(() => document.documentElement.removeAttribute('data-tema'))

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
  it('la cabecera y el pie llevan la «S» de SGIP, decorativa, junto al nombre', () => {
    const { container } = pintar()
    const enlace = screen.getByRole('link', { name: 'SGIP, ir al inicio' })
    for (const sitio of [enlace, container.querySelector('.landing-pie-marca')]) {
      const s = sitio.querySelector('.landing-marca img[src="/marca/sgip-s.svg"]')
      expect(s).not.toBeNull()
      expect(s).toHaveAttribute('alt', '')
      expect(within(sitio).getByText('SGIP')).toBeVisible()
    }
    expect(container.querySelector('.landing-marca-sello')).toBeNull()
  })

  it('la «S» tiene ancho y alto fijos de 32 px, que ganan al height:auto de las imágenes', () => {
    const css = readFileSync('src/estilos/landing.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
    const s = css.match(/\.landing-marca \.marca-sgip__s\s*\{([^}]*)\}/)?.[1] ?? ''
    expect(s).toMatch(/width:\s*32px/)
    expect(s).toMatch(/height:\s*32px/)
    expect(css).toMatch(/\.landing-marca\s*\{[^}]*gap:\s*var\(--espacio-2\)/)
    expect(css).not.toMatch(/landing-marca-sello/)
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
