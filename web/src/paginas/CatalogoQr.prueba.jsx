import { readFileSync } from 'node:fs'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { encode } from 'uqr'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import CatalogoQr from './CatalogoQr.jsx'
import { api } from '../servicios/api.js'
import { cambiarActivo, cambiarClave, estadoCatalogo } from '../servicios/catalogoPublico.js'
import { vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { guardarSesion } from '../servicios/sesion.js'

vi.mock('../servicios/api.js', () => ({ api: { empresa: vi.fn() }, ErrorApi: class extends Error {} }))
vi.mock('../servicios/catalogoPublico.js', async (original) => ({
  ...(await original()),
  estadoCatalogo: vi.fn(), cambiarActivo: vi.fn(), cambiarClave: vi.fn(),
}))

const EMPRESA = { nombreComercial: 'Tornillos del Sur', razonSocial: 'Tornillos del Sur S.A.S.', logoUrl: null }
const montar = () => render(<MemoryRouter><CatalogoQr /></MemoryRouter>)

beforeEach(() => {
  sessionStorage.clear()
  guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
  vaciarEmpresaActual()
  api.empresa.mockReset()
  api.empresa.mockResolvedValue(EMPRESA)
  vi.mocked(estadoCatalogo).mockReset()
  vi.mocked(cambiarActivo).mockReset()
  vi.mocked(cambiarClave).mockReset()
  vi.mocked(estadoCatalogo).mockResolvedValue({ activo: false, clave: null })
})

describe('Catálogo QR apagado', () => {
  it('explica qué es y ofrece «Publicar catálogo»', async () => {
    montar()
    expect(await screen.findByRole('button', { name: 'Publicar catálogo' })).toBeInTheDocument()
    expect(screen.getByText(/sin iniciar sesión/i)).toBeInTheDocument()
    expect(screen.queryByRole('img', { name: /código qr/i })).not.toBeInTheDocument()
  })

  it('al publicar llama al servicio y muestra el código', async () => {
    vi.mocked(cambiarActivo).mockResolvedValue({ activo: true, clave: 'k123' })
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Publicar catálogo' }))
    expect(cambiarActivo).toHaveBeenCalledWith(true)
    expect(await screen.findByRole('img', { name: /código qr/i })).toBeInTheDocument()
  })

  it('si el plan no lo incluye (403) muestra el mensaje del servidor', async () => {
    vi.mocked(cambiarActivo).mockRejectedValue(Object.assign(new Error('Tu plan no incluye el catálogo QR.'), { estado: 403 }))
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Publicar catálogo' }))
    expect(await screen.findByText('Tu plan no incluye el catálogo QR.')).toBeInTheDocument()
  })
})

describe('Catálogo QR encendido', () => {
  beforeEach(() => {
    vi.mocked(estadoCatalogo).mockResolvedValue({ activo: true, clave: 'k123' })
    vi.spyOn(window, 'print').mockImplementation(() => {})
  })

  it('muestra el código, el enlace y las cuatro acciones', async () => {
    montar()
    expect(await screen.findByRole('img', { name: /código qr/i, hidden: false })).toBeInTheDocument()
    expect(screen.getByText(`${window.location.origin}/c/k123`, { selector: '.catalogo-qr-enlace' })).toBeInTheDocument()
    for (const n of ['Copiar enlace', 'Imprimir cartel', 'Cambiar enlace', 'Dejar de publicar']) {
      expect(screen.getByRole('button', { name: n })).toBeInTheDocument()
    }
  })

  it('el QR codifica el enlace del catálogo', async () => {
    montar()
    const svg = await screen.findByRole('img', { name: /código qr/i })
    const { data } = encode(`${window.location.origin}/c/k123`)
    const margen = 4
    const dibujadas = [...svg.querySelector('path').getAttribute('d').matchAll(/M(\d+),(\d+)h1v1h-1z/g)]
      .map((m) => `${Number(m[1]) - margen},${Number(m[2]) - margen}`).sort()
    const esperadas = data.flatMap((fila, y) => fila.flatMap((c, x) => (c ? [`${x},${y}`] : []))).sort()
    expect(dibujadas).toEqual(esperadas)
  })

  it('«Imprimir cartel» espera al nombre real del negocio', async () => {
    api.empresa.mockReturnValue(new Promise(() => {}))
    montar()
    expect(await screen.findByRole('button', { name: 'Imprimir cartel' })).toBeDisabled()
    expect(screen.queryByText('Mi negocio')).not.toBeInTheDocument()
  })

  it('«Imprimir cartel» sigue apagado si la empresa no se pudo leer', async () => {
    api.empresa.mockRejectedValue(new Error('caído'))
    montar()
    expect(await screen.findByRole('button', { name: 'Imprimir cartel' })).toBeDisabled()
  })

  it('«Copiar enlace» no lleva ícono', async () => {
    montar()
    expect((await screen.findByRole('button', { name: 'Copiar enlace' })).querySelector('svg')).toBeNull()
  })

  it('si cambiar el enlace falla, la confirmación sigue abierta y se ve el error', async () => {
    vi.mocked(cambiarClave).mockRejectedValue(new Error('No se pudo cambiar el enlace.'))
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Cambiar enlace' }))
    await userEvent.click(screen.getByRole('button', { name: 'Sí, cambiar el enlace' }))
    expect(await screen.findByText('No se pudo cambiar el enlace.')).toBeInTheDocument()
    expect(screen.getByText(/dejarán de funcionar/i)).toBeInTheDocument()
  })

  it('el cartel lleva el nombre del negocio y el texto literal', async () => {
    montar()
    await screen.findByRole('button', { name: 'Imprimir cartel' })
    const cartel = document.querySelector('.catalogo-qr-cartel')
    expect(cartel).toHaveTextContent('Tornillos del Sur')
    expect(cartel).toHaveTextContent('Escanea y mira nuestros productos y precios')
    expect(cartel.querySelector('svg[role="img"]')).not.toBeNull()
  })

  it('«Copiar enlace» copia el enlace y lo confirma', async () => {
    const escribir = vi.fn().mockResolvedValue()
    Object.defineProperty(navigator, 'clipboard', { value: { writeText: escribir }, configurable: true })
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Copiar enlace' }))
    expect(escribir).toHaveBeenCalledWith(`${window.location.origin}/c/k123`)
    expect(await screen.findByText('Enlace copiado')).toBeInTheDocument()
  })

  it('«Imprimir cartel» llama a window.print', async () => {
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Imprimir cartel' }))
    expect(window.print).toHaveBeenCalledTimes(1)
  })

  it('«Cambiar enlace» pide confirmar en la pantalla; Cancelar no llama al servicio', async () => {
    const confirmar = vi.spyOn(window, 'confirm')
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Cambiar enlace' }))
    expect(screen.getByText(/dejarán de funcionar/i)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(cambiarClave).not.toHaveBeenCalled()
    expect(screen.queryByText(/dejarán de funcionar/i)).not.toBeInTheDocument()
    expect(confirmar).not.toHaveBeenCalled()
  })

  it('confirmar el cambio llama al servicio y muestra el enlace nuevo', async () => {
    vi.mocked(cambiarClave).mockResolvedValue({ activo: true, clave: 'nueva9' })
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Cambiar enlace' }))
    await userEvent.click(screen.getByRole('button', { name: 'Sí, cambiar el enlace' }))
    expect(cambiarClave).toHaveBeenCalledTimes(1)
    expect(await screen.findByText(`${window.location.origin}/c/nueva9`, { selector: '.catalogo-qr-enlace' })).toBeInTheDocument()
  })

  it('«Dejar de publicar» apaga y vuelve a la pantalla apagada', async () => {
    vi.mocked(cambiarActivo).mockResolvedValue({ activo: false, clave: 'k123' })
    montar()
    await userEvent.click(await screen.findByRole('button', { name: 'Dejar de publicar' }))
    expect(cambiarActivo).toHaveBeenCalledWith(false)
    expect(await screen.findByRole('button', { name: 'Publicar catálogo' })).toBeInTheDocument()
  })

  it('con origen local avisa que el enlace solo abre en este computador', async () => {
    montar() // jsdom corre en http://localhost
    expect(await screen.findByText(/solo abre en este computador hasta que SGIP esté publicado en internet/i)).toBeInTheDocument()
  })

  it('con un origen público no muestra ese aviso', async () => {
    vi.stubGlobal('location', new URL('https://tienda.example/catalogo-qr'))
    try {
      montar()
      await screen.findByRole('button', { name: 'Copiar enlace' })
      expect(screen.getByText('https://tienda.example/c/k123', { selector: '.catalogo-qr-enlace' })).toBeInTheDocument()
      expect(screen.queryByText(/solo abre en este computador/i)).not.toBeInTheDocument()
    } finally {
      vi.unstubAllGlobals()
    }
  })
})

describe('Catálogo QR con error', () => {
  it('si no se puede leer el estado, ofrece reintentar', async () => {
    vi.mocked(estadoCatalogo).mockRejectedValueOnce(new Error('caído')).mockResolvedValue({ activo: false, clave: null })
    montar()
    await userEvent.click(await screen.findByRole('button', { name: /reintentar/i }))
    expect(await screen.findByRole('button', { name: 'Publicar catálogo' })).toBeInTheDocument()
  })
})

describe('hoja de impresión', () => {
  it('al imprimir oculta el armazón y lo deja en bloque', () => {
    const css = readFileSync('src/estilos/catalogo-qr.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
    const print = css.slice(css.indexOf('@media print'))
    expect(print).toMatch(/\.menu-lateral,\s*\.armazon-barra,\s*\.armazon-velo,\s*\.saltar\s*\{\s*display:\s*none\s*!important/)
    expect(print).toMatch(/\.armazon\s*\{\s*display:\s*block;\s*min-height:\s*0/)
  })
})
