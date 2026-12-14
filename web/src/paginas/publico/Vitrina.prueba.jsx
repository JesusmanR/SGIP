/** Página pública del catálogo: lo que ve un cliente al escanear el QR, sin cuenta. */
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Route, Routes } from 'react-router'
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
const pagina = (elementos, total = elementos.length, n = 0) => ({ elementos, total, pagina: n, tamano: 24 })

function montar() {
  return render(
    <MemoryRouter initialEntries={[`/c/${CLAVE}`]}>
      <Link to={`/c/${'C'.repeat(32)}`}>otro</Link>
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

  it('buscar pide la búsqueda y vuelve a la primera página (0)', async () => {
    montar()
    await screen.findByText('Producto 1')
    await userEvent.type(screen.getByRole('searchbox', { name: /buscar/i }), 'tubo')
    await waitFor(() => expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ busqueda: 'tubo', pagina: 0 })))
  })

  it('la píldora de categoría pide esa categoría', async () => {
    montar()
    await screen.findByText('Producto 1')
    await userEvent.click(screen.getByRole('button', { name: 'Tornillos' }))
    await waitFor(() => expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ categoria: 2, pagina: 0 })))
    expect(screen.getByRole('button', { name: 'Tornillos' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('«Ver más» pide la página siguiente y agrega las tarjetas; se oculta al terminar', async () => {
    const primera = Array.from({ length: 24 }, (_, i) => producto(i + 1))
    productos.mockResolvedValueOnce(pagina(primera, 26)).mockResolvedValueOnce(pagina([producto(25), producto(26)], 26, 1))
    montar()
    await screen.findByText('Producto 24')
    await userEvent.click(screen.getByRole('button', { name: /ver más/i }))
    expect(await screen.findByText('Producto 26')).toBeInTheDocument()
    expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ pagina: 1 }))
    expect(screen.getByText('Producto 1')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /ver más/i })).toBeNull()
  })

  it('la primera carga pide la página 0 (el servidor cuenta desde 0)', async () => {
    montar()
    await screen.findByText('Producto 1')
    expect(productos).toHaveBeenCalledTimes(1)
    expect(productos.mock.calls[0][1].pagina ?? 0).toBe(0)
  })

  it('con 7 productos en la página 0 no dice que no hay resultados ni ofrece «Ver más»', async () => {
    productos.mockResolvedValue(pagina(Array.from({ length: 7 }, (_, i) => producto(i + 1)), 7))
    montar()
    await screen.findByText('Producto 7')
    expect(screen.queryByText(/no encontramos productos/i)).toBeNull()
    expect(screen.queryByRole('button', { name: /ver más/i })).toBeNull()
  })

  it('con búsqueda y sin resultados dice que no encontró', async () => {
    productos.mockResolvedValueOnce(pagina([producto(1)])).mockResolvedValue(pagina([], 0))
    montar()
    await screen.findByText('Producto 1')
    await userEvent.type(screen.getByRole('searchbox', { name: /buscar/i }), 'zzz')
    expect(await screen.findByText(/no encontramos productos/i)).toBeInTheDocument()
  })

  it('con categoría y sin resultados dice que no encontró', async () => {
    productos.mockResolvedValueOnce(pagina([producto(1)])).mockResolvedValue(pagina([], 0))
    montar()
    await screen.findByText('Producto 1')
    await userEvent.click(screen.getByRole('button', { name: 'Tornillos' }))
    expect(await screen.findByText(/no encontramos productos/i)).toBeInTheDocument()
  })

  it('sin filtros y con el catálogo vacío dice que aún no hay productos', async () => {
    productos.mockResolvedValue(pagina([], 0))
    montar()
    expect(await screen.findByText('Este negocio aún no tiene productos publicados.')).toBeInTheDocument()
    expect(screen.queryByText(/no encontramos productos/i)).toBeNull()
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

  it('«Reintentar» tras fallar un filtro repite ese filtro desde la página 0 y reemplaza la lista', async () => {
    montar()
    await screen.findByText('Producto 1')
    productos.mockRejectedValueOnce(new Error('red')).mockResolvedValue(pagina([producto(9)]))
    await userEvent.click(screen.getByRole('button', { name: 'Tornillos' }))
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(screen.queryByText('Producto 1')).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: /reintentar/i }))
    expect(await screen.findByText('Producto 9')).toBeInTheDocument()
    expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ categoria: 2, pagina: 0 }))
    expect(screen.queryByText('Producto 1')).toBeNull()
  })

  it('«Ver más» que falla y se reintenta pide la página 1 y agrega a la lista', async () => {
    const primera = Array.from({ length: 24 }, (_, i) => producto(i + 1))
    productos.mockResolvedValueOnce(pagina(primera, 26))
      .mockRejectedValueOnce(new Error('red'))
      .mockResolvedValueOnce(pagina([producto(25), producto(26)], 26, 1))
    montar()
    await screen.findByText('Producto 24')
    await userEvent.click(screen.getByRole('button', { name: /ver más/i }))
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /reintentar/i }))
    expect(await screen.findByText('Producto 26')).toBeInTheDocument()
    expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ pagina: 1 }))
    expect(screen.getByText('Producto 1')).toBeInTheDocument()
    expect(screen.getByText('Producto 24')).toBeInTheDocument()
  })

  it('el aviso para lectores de pantalla ya está montado, vacío, mientras carga', async () => {
    productos.mockImplementation(() => new Promise(() => {}))
    montar()
    await screen.findByRole('heading', { name: 'Black Steel Parts' })
    const aviso = document.querySelector('p.oculto-visualmente[role="status"]')
    expect(aviso).not.toBeNull()
    expect(aviso).toHaveTextContent('')
  })

  it('un logo que no carga no se pinta', async () => {
    montar()
    await screen.findByText('Producto 1')
    const logo = document.querySelector('.vitrina-logo')
    expect(logo).not.toBeNull()
    fireEvent.error(logo)
    expect(document.querySelector('.vitrina-logo')).toBeNull()
  })

  it('al cambiar la clave con la página montada no se arrastran los filtros', async () => {
    montar()
    await screen.findByText('Producto 1')
    await userEvent.type(screen.getByRole('searchbox', { name: /buscar/i }), 'tubo')
    await waitFor(() => expect(productos).toHaveBeenLastCalledWith(CLAVE, expect.objectContaining({ busqueda: 'tubo' })))
    await userEvent.click(screen.getByRole('button', { name: 'Tornillos' }))
    await userEvent.click(screen.getByRole('link', { name: 'otro' }))
    const otra = 'C'.repeat(32)
    await waitFor(() => expect(portada).toHaveBeenLastCalledWith(otra))
    await screen.findByText('Producto 1')
    expect(screen.getByRole('searchbox', { name: /buscar/i })).toHaveValue('')
    const ultima = productos.mock.calls.at(-1)
    expect(ultima[0]).toBe(otra)
    expect(ultima[1].busqueda).toBeFalsy()
    expect(ultima[1].categoria ?? null).toBeNull()
  })

  it('si dos respuestas llegan en orden inverso gana la última solicitud', async () => {
    montar()
    await screen.findByText('Producto 1')
    let resolver1
    let resolver2
    productos
      .mockImplementationOnce(() => new Promise((r) => { resolver1 = r }))
      .mockImplementationOnce(() => new Promise((r) => { resolver2 = r }))
    await userEvent.click(screen.getByRole('button', { name: 'Tornillos' }))
    await userEvent.click(screen.getByRole('button', { name: 'Todos' }))
    resolver2(pagina([producto(9)]))
    await screen.findByText('Producto 9')
    resolver1(pagina([producto(8)]))
    await new Promise((r) => { setTimeout(r, 20) })
    expect(screen.queryByText('Producto 8')).toBeNull()
    expect(screen.getByText('Producto 9')).toBeInTheDocument()
  })

  it('el buscador admite hasta 60 caracteres', async () => {
    montar()
    expect(await screen.findByRole('searchbox', { name: /buscar/i })).toHaveAttribute('maxlength', '60')
  })

  it('anuncia a los lectores de pantalla cuántos productos hay', async () => {
    montar()
    const anuncio = await screen.findByText('3 productos')
    expect(anuncio).toHaveAttribute('role', 'status')
    expect(anuncio).toHaveClass('oculto-visualmente')
  })

  it('en singular dice «1 producto»', async () => {
    productos.mockResolvedValue(pagina([producto(1)], 1))
    montar()
    expect(await screen.findByText('1 producto')).toBeInTheDocument()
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
