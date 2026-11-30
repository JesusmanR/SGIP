/**
 * Catálogo · vista opcional de tarjetas.
 *
 * La tabla sigue siendo la vista por omisión. Estas pruebas protegen lo que
 * la tarjeta no puede perder respecto de la fila (RF-32, RF-33), lo que
 * quien vende no debe ver aunque cambie de vista, y que un
 * `localStorage` bloqueado no tumbe la pantalla.
 */
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import Catalogo from './Catalogo.jsx'
import { api } from '../servicios/api.js'
import { guardarSesion } from '../servicios/sesion.js'
import { CATEGORIAS, CEL, MON, PC, PROVEEDORES } from '../prueba/productos.js'

vi.mock('../servicios/api.js', () => ({
  api: {
    catalogo: vi.fn(),
    categorias: vi.fn(),
    proveedores: vi.fn(),
    imagenesDe: vi.fn(),
    hacerPrincipal: vi.fn(),
  },
  ErrorApi: class extends Error {},
  imagenAutenticada: vi.fn(async () => 'blob:simulada'),
}))

const montar = () => render(<MemoryRouter><Catalogo /></MemoryRouter>)
const pasarLaEspera = () => act(async () => { await vi.advanceTimersByTimeAsync(400) })
async function conFilas() {
  await pasarLaEspera()
  await waitFor(() => expect(screen.getByText('PC-001', { exact: false })).toBeInTheDocument())
}
const teclado = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

const CLAVE = (id) => `sgip.catalogo.vista.${id}`
const entrarComo = (rol, usuarioId = 7) => guardarSesion({ token: 't', nombre: 'Ana', rol, usuarioId })
const conImagen = { ...PC, imagenPrincipalId: 5, tieneImagen: 1 }
const conAlertas = { ...CEL, tributacionSinConfigurar: 1, costoProvisional: 1, proveedorId: 9 }
const tarjeta = (codigo) => screen.getAllByRole('listitem').find((li) => li.textContent.includes(codigo))
const pasarATarjetas = () => teclado().click(screen.getByRole('button', { name: 'Tarjetas' }))

describe('vista de tarjetas del catálogo', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    localStorage.clear()
    entrarComo('ADMINISTRADOR')
    api.catalogo.mockResolvedValue([PC, CEL, MON])
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
    api.imagenesDe.mockResolvedValue([])
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('abreEnTablaPorOmision: el selector son dos botones con aria-pressed', async () => {
    montar()
    await conFilas()
    expect(screen.getByRole('table', { name: 'Productos del catálogo' })).toBeInTheDocument()
    const grupo = screen.getByRole('group', { name: 'Vista de la lista' })
    expect(within(grupo).getAllByRole('button')).toHaveLength(2)
    expect(within(grupo).getByRole('button', { name: 'Tabla' })).toHaveAttribute('aria-pressed', 'true')
    expect(within(grupo).getByRole('button', { name: 'Tarjetas' })).toHaveAttribute('aria-pressed', 'false')
  })

  it('cambiaATarjetasYLoRecuerda: por persona, no por equipo', async () => {
    const primera = montar()
    await conFilas()
    await pasarATarjetas()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    const lista = screen.getByRole('list', { name: 'Productos' })
    expect(within(lista).getAllByRole('listitem')).toHaveLength(3)
    expect(screen.getByRole('button', { name: 'Tarjetas' })).toHaveAttribute('aria-pressed', 'true')
    expect(localStorage.getItem(CLAVE(7))).toBe('tarjetas')
    primera.unmount()

    montar()
    await conFilas()
    expect(screen.getByRole('list', { name: 'Productos' })).toBeInTheDocument()
    cleanup()

    entrarComo('VENDEDOR', 8)
    montar()
    await conFilas()
    expect(screen.getByRole('table')).toBeInTheDocument()
  })

  it('sinLocalStorageAbreEnTabla: si el acceso lanza, la pantalla carga y cambiar no rompe', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('bloqueado') })
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('bloqueado') })
    montar()
    await conFilas()
    expect(screen.getByRole('table')).toBeInTheDocument()
    await pasarATarjetas()
    expect(screen.getByRole('list', { name: 'Productos' })).toBeInTheDocument()
  })

  it('un valor desconocido guardado abre en tabla', async () => {
    localStorage.setItem(CLAVE(7), 'galaxia')
    montar()
    await conFilas()
    expect(screen.getByRole('table')).toBeInTheDocument()
  })

  it('tarjetaMuestraLoMismoQueLaFila: código, nombre, categoría, precios con anotación, existencia y mínimo', async () => {
    montar()
    await conFilas()
    await pasarATarjetas()
    const t = tarjeta('PC-001')
    expect(t).toHaveTextContent('Portátil Lenovo V15')
    expect(t).toHaveTextContent('Computadores')
    expect(t).toHaveTextContent('2.520.000')
    expect(t).toHaveTextContent('cerca del umbral')
    expect(t).toHaveTextContent('2.625.000')
    expect(t).toHaveTextContent('con IVA 3.123.750')
    expect(within(t).getByText('cruza el umbral')).toBeInTheDocument()
    expect(t).toHaveTextContent('mín. 3')
    expect(within(t).getByText('12')).toBeInTheDocument()
    expect(within(t).getByText('Disponible')).toBeInTheDocument()
    expect(tarjeta('MON-001')).toHaveTextContent('Agotado')
  })

  it('un precio de crédito que falta se dice con una raya, como en la fila', async () => {
    api.catalogo.mockResolvedValue([{ ...CEL, precioCredito: null, totalCredito: null }])
    montar()
    await pasarLaEspera()
    await screen.findByText('CEL-002', { exact: false })
    await pasarATarjetas()
    expect(within(tarjeta('CEL-002')).getByText('—')).toBeInTheDocument()
  })

  it('tarjetaSinImagenMuestraMarcador: sin imagen no hay <img> y queda el recuadro para añadirla', async () => {
    montar()
    await conFilas()
    await pasarATarjetas()
    const t = tarjeta('PC-001')
    expect(within(t).queryByRole('img')).not.toBeInTheDocument()
    expect(within(t).getByRole('button', { name: /subir imágenes.*Portátil Lenovo V15/i })).toHaveTextContent('+')
    expect(within(t).getByRole('button', { name: /añadir imágenes de Portátil/i })).toBeInTheDocument()
  })

  it('vendedorEnTarjetasNoVeCostoNiAlertas', async () => {
    entrarComo('VENDEDOR')
    api.catalogo.mockResolvedValue([conAlertas, PC])
    montar()
    await pasarLaEspera()
    await screen.findByText('CEL-002', { exact: false })
    await pasarATarjetas()
    const lista = screen.getByRole('list', { name: 'Productos' })
    expect(lista).not.toHaveTextContent(/costo/i)
    expect(lista).not.toHaveTextContent(/ganancia/i)
    expect(lista).not.toHaveTextContent(/impuestos sin configurar/i)
    expect(lista).not.toHaveTextContent(/sin proveedor/i)
    expect(lista).not.toHaveTextContent('2.100.000')
    expect(within(lista).queryByRole('button', { name: /^Editar/ })).not.toBeInTheDocument()
  })

  it('adminEnTarjetasVeSusAlertas, el costo y Editar', async () => {
    api.catalogo.mockResolvedValue([conAlertas, PC])
    montar()
    await pasarLaEspera()
    await screen.findByText('CEL-002', { exact: false })
    await pasarATarjetas()
    const t = tarjeta('CEL-002')
    expect(within(t).getByText('Impuestos sin configurar')).toBeInTheDocument()
    expect(within(t).getByText('Costo pendiente de registrar')).toBeInTheDocument()
    expect(t).toHaveTextContent('620.000')
    expect(within(t).getByRole('button', { name: 'Editar Celular Samsung A15' })).toBeInTheDocument()
  })

  it('leyendaRF32EnAmbasVistas: la de administrador y la de quien vende', async () => {
    montar()
    await conFilas()
    expect(screen.getByText(/«sobre el precio»/i, { selector: '.leyenda' })).toBeInTheDocument()
    await pasarATarjetas()
    expect(screen.getByText(/«sobre el precio»/i, { selector: '.leyenda' })).toBeInTheDocument()
    cleanup()

    entrarComo('VENDEDOR')
    montar()
    await conFilas()
    expect(screen.getByText(/«cerca del umbral»/i, { selector: '.leyenda' })).toBeInTheDocument()
    await pasarATarjetas()
    expect(screen.getByText(/«cerca del umbral»/i, { selector: '.leyenda' })).toBeInTheDocument()
  })

  it('imagenesDiferidas: loading lazy y decoding async, sin pedir nada nuevo a la API', async () => {
    api.catalogo.mockResolvedValue([conImagen])
    montar()
    await pasarLaEspera()
    const enTabla = await screen.findByRole('img', { name: /Imagen de Portátil/ })
    expect(enTabla).toHaveAttribute('loading', 'lazy')
    await pasarATarjetas()
    const enTarjeta = await screen.findByRole('img', { name: /Imagen de Portátil/ })
    expect(enTarjeta).toHaveAttribute('loading', 'lazy')
    expect(enTarjeta).toHaveAttribute('decoding', 'async')
    expect(api.catalogo).toHaveBeenCalledTimes(1)
  })

  it('limpiarFiltros: un solo botón, el de la barra, y limpia', async () => {
    montar()
    await conFilas()
    expect(screen.queryByRole('button', { name: /limpiar/i })).not.toBeInTheDocument()
    await teclado().type(screen.getByLabelText(/buscar/i), 'PC')
    const barra = screen.getByRole('search')
    expect(screen.getAllByRole('button', { name: /limpiar/i })).toHaveLength(1)
    await teclado().click(within(barra).getByRole('button', { name: /limpiar/i }))
    expect(screen.getByLabelText(/buscar/i)).toHaveValue('')
  })
})
