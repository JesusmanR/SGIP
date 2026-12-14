/** Página pública del catálogo: lo que ve un cliente al escanear el QR, sin cuenta. */
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import Vitrina from './Vitrina.jsx'
import { CatalogoNoDisponible, portada, productos } from '../../servicios/vitrina.js'

vi.mock('../../servicios/vitrina.js', async (original) => ({
  ...(await original()),
  portada: vi.fn(),
  productos: vi.fn(),
}))

const CLAVE = 'B'.repeat(32)
const PORTADA = { negocio: 'Black Steel Parts', tieneLogo: true, categorias: [{ categoriaId: 1, nombre: 'Tubos' }, { categoriaId: 2, nombre: 'Tornillos' }] }
const producto = (id, extra = {}) => ({
  productoId: id, nombre: `Producto ${id}`, presentacion: 'Caja x 10', categoria: 'Tubos', precio: 12500, disponible: true, tieneImagen: false, ...extra,
})
const pagina = (elementos, total = elementos.length, n = 1) => ({ elementos, total, pagina: n, tamano: 24 })

function montar() {
  return render(
    <MemoryRouter initialEntries={[`/c/${CLAVE}`]}>
      <Routes><Route path="/c/:clave" element={<Vitrina />} /></Routes>
    </MemoryRouter>,
  )
}

describe('vitrina pública', () => {
  beforeEach(() => {
    portada.mockResolvedValue(PORTADA)
    productos.mockResolvedValue(pagina([producto(1), producto(2, { disponible: false }), producto(3, { precio: null, tieneImagen: true })]))
  })
  afterEach(() => { cleanup(); vi.clearAllMocks() })

  it('muestra el negocio, el logo y las tarjetas con nombre, categoría y precio en pesos', async () => {
    montar()
    expect(await screen.findByRole('heading', { name: 'Black Steel Parts' })).toBeInTheDocument()
    expect(document.querySelector(`img[src="/api/v1/publico/catalogos/${CLAVE}/logo"]`)).not.toBeNull()
    const tarjeta = (await screen.findByText('Producto 1')).closest('article')
    expect(within(tarjeta).getByText('Tubos')).toBeInTheDocument()
    expect(tarjeta.textContent).toMatch(/\$\s?12\.500/)
    expect(within(tarjeta).getByText('Disponible')).toBeInTheDocument()
  })

  it('marca «Agotado» y «Pregunta el precio»', async () => {
    montar()
    const agotado = (await screen.findByText('Producto 2')).closest('article')
    expect(within(agotado).getByText('Agotado')).toBeInTheDocument()
    const sinPrecio = screen.getByText('Producto 3').closest('article')
    expect(within(sinPrecio).getByText('Pregunta el precio')).toBeInTheDocument()
  })

  it('la imagen lleva el nombre como alt y apunta a la ruta pública', async () => {
    montar()
    const img = await screen.findByAltText('Producto 3')
    expect(img.getAttribute('src')).toBe(`/api/v1/publico/catalogos/${CLAVE}/productos/3/imagen`)
  })

  it('buscar pide la búsqueda y vuelve a la página 1', async () => {
    montar()
    await screen.findByText('Producto 1')
    await userEvent.type(screen.getByRole('searchbox', { name: /buscar/i }), 'tubo')
    await waitFor(() => expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ busqueda: 'tubo', pagina: 1 })))
  })

  it('la píldora de categoría pide esa categoría', async () => {
    montar()
    await screen.findByText('Producto 1')
    await userEvent.click(screen.getByRole('button', { name: 'Tornillos' }))
    await waitFor(() => expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ categoria: 2, pagina: 1 })))
    expect(screen.getByRole('button', { name: 'Tornillos' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('«Ver más» pide la página siguiente y agrega las tarjetas; se oculta al terminar', async () => {
    const primera = Array.from({ length: 24 }, (_, i) => producto(i + 1))
    productos.mockResolvedValueOnce(pagina(primera, 26)).mockResolvedValueOnce(pagina([producto(25), producto(26)], 26, 2))
    montar()
    await screen.findByText('Producto 24')
    await userEvent.click(screen.getByRole('button', { name: /ver más/i }))
    expect(await screen.findByText('Producto 26')).toBeInTheDocument()
    expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ pagina: 2 }))
    expect(screen.getByText('Producto 1')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /ver más/i })).toBeNull()
  })

  it('sin resultados lo dice', async () => {
    productos.mockResolvedValue(pagina([]))
    montar()
    expect(await screen.findByText(/no encontramos productos/i)).toBeInTheDocument()
  })

  it('un 404 dice «Este catálogo no está disponible», sin más', async () => {
    portada.mockRejectedValue(new CatalogoNoDisponible())
    montar()
    expect(await screen.findByText('Este catálogo no está disponible')).toBeInTheDocument()
    expect(screen.queryByRole('searchbox')).toBeNull()
  })

  it('un fallo de red se anuncia y se puede reintentar', async () => {
    portada.mockRejectedValueOnce(new Error('red'))
    montar()
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /reintentar/i }))
    expect(await screen.findByText('Producto 1')).toBeInTheDocument()
  })

  it('pone referrer y noindex mientras está montada y los quita al salir', async () => {
    const { unmount } = montar()
    await screen.findByText('Producto 1')
    expect(document.querySelector('meta[name="referrer"][content="no-referrer"]')).not.toBeNull()
    expect(document.querySelector('meta[name="robots"][content="noindex"]')).not.toBeNull()
    unmount()
    expect(document.querySelector('meta[name="referrer"]')).toBeNull()
    expect(document.querySelector('meta[name="robots"]')).toBeNull()
  })

  it('lleva el pie «Catálogo hecho con SGIP»', async () => {
    montar()
    expect(await screen.findByText(/catálogo hecho con sgip/i)).toBeInTheDocument()
  })
})
