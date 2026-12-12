/**
 * Pantalla del catálogo: cabecera, estados, tabla o tarjetas y teclado.
 *
 * Complementa a Catalogo.prueba.jsx, que cubre las reglas de precio.
 * Aquí se protege lo que ve y hace quien usa la pantalla: un único
 * título, la carga, el error con reintento, el vacío con su salida, el
 * estado de existencia con palabras y los diálogos que se cierran con
 * el teclado.
 */
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import Catalogo from './Catalogo.jsx'
import { api } from '../servicios/api.js'
import { guardarSesion } from '../servicios/sesion.js'
import { subirImagenes } from '../servicios/subidas.js'
import { CATEGORIAS, CEL, MON, PC, PROVEEDORES, fila, pagina } from '../prueba/productos.js'

vi.mock('../servicios/api.js', () => ({
  api: {
    catalogoPagina: vi.fn(),
    categorias: vi.fn(),
    proveedores: vi.fn(),
    imagenesDe: vi.fn(),
    hacerPrincipal: vi.fn(),
  },
  ErrorApi: class extends Error {},
  imagenAutenticada: vi.fn(async () => 'blob:simulada'),
}))
vi.mock('../servicios/subidas.js', () => ({
  MAXIMO_POR_PRODUCTO: 5,
  subirImagenes: vi.fn(),
}))

const montar = (ruta = '/catalogo') => render(<MemoryRouter initialEntries={[ruta]}><Catalogo /></MemoryRouter>)
const pasarLaEspera = () => act(async () => { await vi.advanceTimersByTimeAsync(400) })
async function conFilas() {
  await pasarLaEspera()
  await waitFor(() => expect(screen.getByText('PC-001', { exact: false })).toBeInTheDocument())
}
const teclado = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime })

describe('pantalla del catálogo', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'ADMINISTRADOR' })
    api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
    api.imagenesDe.mockResolvedValue([])
  })
  afterEach(() => { vi.useRealTimers(); vi.clearAllMocks() })

  describe('cabecera', () => {
    it('tiene un único h1, «Catálogo»', async () => {
      montar()
      await conFilas()
      const h1 = screen.getAllByRole('heading', { level: 1 })
      expect(h1).toHaveLength(1)
      expect(h1[0]).toHaveTextContent('Catálogo')
    })

    it('el administrador tiene sus acciones en la cabecera', async () => {
      montar()
      await conFilas()
      const cabecera = screen.getByRole('banner')
      expect(within(cabecera).getByRole('button', { name: 'Categorías' })).toBeInTheDocument()
      expect(within(cabecera).getByRole('button', { name: 'Nuevo producto' })).toBeInTheDocument()
    })

    it('quien vende ve el título y ninguna acción de administración', async () => {
      guardarSesion({ token: 't', nombre: 'Luis', rol: 'VENDEDOR' })
      montar()
      await conFilas()
      expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Catálogo')
      expect(screen.queryByRole('button', { name: 'Categorías' })).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Nuevo producto' })).not.toBeInTheDocument()
    })
  })

  describe('estados', () => {
    it('mientras carga dice que está cargando y no muestra una tabla vacía', async () => {
      api.catalogoPagina.mockReturnValue(new Promise(() => {}))
      montar()
      await pasarLaEspera()
      expect(screen.getByRole('status')).toHaveTextContent(/cargando/i)
      expect(screen.queryByRole('table')).not.toBeInTheDocument()
      expect(screen.queryByText(/catálogo está vacío/i)).not.toBeInTheDocument()
    })

    it('si falla dice qué pasó y deja reintentar', async () => {
      api.catalogoPagina.mockRejectedValueOnce(new Error('El servidor no respondió.'))
      montar()
      await pasarLaEspera()
      const alerta = await screen.findByRole('alert')
      expect(alerta).toHaveTextContent('El servidor no respondió.')

      await teclado().click(within(alerta).getByRole('button', { name: 'Reintentar' }))
      await pasarLaEspera()
      await waitFor(() => expect(fila(screen, 'PC-001')).toBeInTheDocument())
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      expect(api.catalogoPagina).toHaveBeenCalledTimes(2)
    })

    it('un catálogo vacío lo dice y no ofrece limpiar filtros que no hay', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([]))
      montar()
      await pasarLaEspera()
      expect(await screen.findByText(/catálogo está vacío/i)).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /limpiar filtros/i })).not.toBeInTheDocument()
    })

    it('sin coincidencias con filtros ofrece quitarlos, y al quitarlos vuelve a consultar', async () => {
      api.catalogoPagina.mockResolvedValueOnce(pagina([PC, CEL, MON])).mockResolvedValueOnce(pagina([]))
      montar()
      await conFilas()
      await teclado().type(screen.getByLabelText(/buscar/i), 'zzz')
      await pasarLaEspera()
      expect(await screen.findByText(/ningún producto coincide/i)).toBeInTheDocument()

      api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
      // El único «Limpiar filtros» es el de la barra (el vacío ya no repite el botón).
      await teclado().click(within(screen.getByRole('search')).getByRole('button', { name: /limpiar filtros/i }))
      await pasarLaEspera()
      await waitFor(() => expect(fila(screen, 'PC-001')).toBeInTheDocument())
      expect(screen.getByLabelText(/buscar/i)).toHaveValue('')
    })
  })

  describe('la lista', () => {
    it('es una tabla con nombre y no va dentro de otra tarjeta', async () => {
      montar()
      await conFilas()
      expect(screen.getByRole('table', { name: /productos del catálogo/i })).toBeInTheDocument()
      expect(document.querySelector('.tarjeta .tabla-tarjetas-caja')).toBeNull()
    })

    it('el estado de existencia se dice con palabras, no con el código del servidor', async () => {
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).toHaveTextContent('Disponible')
      expect(fila(screen, 'CEL-002')).toHaveTextContent('Stock bajo')
      expect(fila(screen, 'MON-001')).toHaveTextContent('Agotado')
      for (const codigo of ['ACTIVO', 'CRITICO', 'AGOTADO']) {
        expect(screen.queryByText(codigo)).not.toBeInTheDocument()
      }
    })

    it('la existencia lleva su mínimo debajo', async () => {
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).toHaveTextContent('mín. 3')
    })

    it('el filtro de existencia usa las mismas palabras', async () => {
      montar()
      await conFilas()
      const filtro = screen.getByLabelText(/existencia/i)
      expect(within(filtro).getByRole('option', { name: 'Disponible' })).toHaveValue('ACTIVO')
      expect(within(filtro).getByRole('option', { name: 'Stock bajo' })).toHaveValue('CRITICO')
    })

    it('cada celda lleva su rótulo para la vista de tarjetas', async () => {
      montar()
      await conFilas()
      const celda = within(fila(screen, 'PC-001')).getByText('Computadores').closest('td')
      expect(celda).toHaveAttribute('data-etiqueta', 'Categoría')
    })
  })

  describe('lo que no ve quien vende', () => {
    it('aunque la respuesta trajera costo, proveedor o margen, no se pintan', async () => {
      guardarSesion({ token: 't', nombre: 'Luis', rol: 'VENDEDOR' })
      montar()
      await conFilas()
      const texto = document.body.textContent
      expect(texto).not.toContain('2.100.000')
      expect(texto).not.toContain(PC.proveedor)
      expect(texto).not.toMatch(/margen|kárdex|kardex/i)
      expect(screen.queryByRole('columnheader', { name: /costo|margen|proveedor/i }))
        .not.toBeInTheDocument()
    })
  })

  describe('imágenes', () => {
    it('lo que el servidor rechaza al subir se dice y no se pierde', async () => {
      subirImagenes.mockResolvedValue({ creadas: [], problemas: ['gato.heic: formato no admitido'] })
      montar()
      await conFilas()
      const entrada = fila(screen, 'PC-001').querySelector('input[type="file"]')
      await userEvent.setup({ applyAccept: false, advanceTimers: vi.advanceTimersByTime })
        .upload(entrada, new File(['x'], 'gato.heic', { type: 'image/heic' }))
      expect(await screen.findByRole('alert')).toHaveTextContent('gato.heic: formato no admitido')
    })
  })

  describe('teclado en los diálogos', () => {
    it('Escape cierra la ficha y el foco vuelve al botón que la abrió', async () => {
      montar()
      await conFilas()
      const boton = within(fila(screen, 'PC-001')).getByRole('button', { name: /editar/i })
      await teclado().click(boton)
      expect(screen.getByRole('dialog')).toBeInTheDocument()
      await teclado().keyboard('{Escape}')
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      expect(boton).toHaveFocus()
    })

    it('Escape cierra las categorías', async () => {
      montar()
      await conFilas()
      await teclado().click(screen.getByRole('button', { name: 'Categorías' }))
      expect(screen.getByRole('dialog', { name: /categorías/i })).toBeInTheDocument()
      await teclado().keyboard('{Escape}')
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    })

    it('Escape cierra la galería', async () => {
      montar()
      await conFilas()
      await teclado().click(within(fila(screen, 'PC-001')).getByRole('button', { name: /añadir imágenes/i }))
      expect(screen.getByRole('dialog', { name: /imágenes de/i })).toBeInTheDocument()
      await teclado().keyboard('{Escape}')
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    })
  })
})

describe('lo que oye y lee quien vende', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Luis', rol: 'VENDEDOR' })
    api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
  })
  afterEach(() => { vi.useRealTimers(); vi.clearAllMocks() })

  it('ni el texto ni los atributos hablan de margen, costo, proveedor o kárdex', async () => {
    montar()
    await conFilas()
    const prohibido = /margen|costo|proveedor|k[áa]rdex/i
    const encontrados = []
    for (const el of document.body.querySelectorAll('*')) {
      for (const a of ['title', 'aria-label', 'alt', 'placeholder', 'data-etiqueta']) {
        if (prohibido.test(el.getAttribute(a) ?? '')) encontrados.push(`${a}: ${el.getAttribute(a)}`)
      }
    }
    expect(encontrados).toEqual([])
    expect(document.body.textContent).not.toMatch(prohibido)
  })

  it('el aviso de cruce de umbral habla del precio a crédito, no del margen', async () => {
    montar()
    await conFilas()
    const insignia = within(fila(screen, 'PC-001')).getByText('cruza el umbral')
    expect(insignia.title).toMatch(/precio a crédito/i)
    expect(insignia).toHaveClass('insignia--aviso', 'insignia--bloque')
  })

  it('no se le ofrece añadir imágenes, que no puede; ver sí, si hay', async () => {
    api.catalogoPagina.mockResolvedValue(pagina([PC, { ...CEL, tieneImagen: 1, imagenPrincipalId: 5 }]))
    montar()
    await conFilas()
    expect(screen.queryByRole('button', { name: /añadir/i })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /ver imágenes de/i })).toBeInTheDocument()
  })
})

describe('el recuadro de imagen del administrador', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'ADMINISTRADOR' })
    api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
  })
  afterEach(() => { vi.useRealTimers(); vi.clearAllMocks() })

  it('su nombre accesible dice de qué producto es', async () => {
    montar()
    await conFilas()
    expect(within(fila(screen, 'PC-001')).getByRole('button', { name: /subir imágenes.*Portátil Lenovo V15/i }))
      .toBeInTheDocument()
  })
})

describe('el catálogo por páginas (RF-16)', () => {
  const otro = { ...CEL, productoId: 77, codigo: 'OTRO-077', nombre: 'Cable largo' }
  const ultimaLlamada = () => api.catalogoPagina.mock.calls.at(-1)[0]

  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'ADMINISTRADOR' })
    api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON], { total: 60 }))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
  })
  afterEach(() => { vi.useRealTimers(); vi.clearAllMocks() })

  it('pide la página 0 y anuncia el total bajo la lista', async () => {
    montar()
    await conFilas()
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ pagina: 0 }))
    expect(screen.getByText('60 productos')).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Páginas del catálogo' })).toHaveTextContent('Página 1 de 3')
  })

  it('con un solo producto dice «1 producto» y no ofrece páginas', async () => {
    api.catalogoPagina.mockResolvedValue(pagina([PC]))
    montar()
    await conFilas()
    expect(screen.getByText('1 producto')).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Páginas del catálogo' })).not.toBeInTheDocument()
  })

  it('«Siguiente» pide la página 1 en seguida, sin esperar el retardo del texto', async () => {
    montar()
    await conFilas()
    api.catalogoPagina.mockClear()
    api.catalogoPagina.mockResolvedValue(pagina([otro], { pagina: 1, total: 60 }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await waitFor(() => expect(api.catalogoPagina).toHaveBeenCalledTimes(1))
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ pagina: 1 }))
    expect(await screen.findByText(/OTRO-077/)).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Páginas del catálogo' })).toHaveTextContent('Página 2 de 3')
  })

  it('mientras llega la página siguiente se conserva la anterior', async () => {
    montar()
    await conFilas()
    api.catalogoPagina.mockReturnValue(new Promise(() => {}))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(screen.getByText(/PC-001/)).toBeInTheDocument()
  })

  it('un filtro de lista desplegable devuelve a la página 0 sin una petición con la página vieja', async () => {
    montar()
    await conFilas()
    api.catalogoPagina.mockResolvedValue(pagina([otro], { pagina: 2, total: 60 }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await screen.findByText(/OTRO-077/)
    api.catalogoPagina.mockClear()

    await teclado().selectOptions(screen.getByLabelText(/existencia/i), 'AGOTADO')
    await waitFor(() => expect(api.catalogoPagina).toHaveBeenCalled())
    await pasarLaEspera()
    expect(api.catalogoPagina).toHaveBeenCalledTimes(1)
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ estado: 'AGOTADO', pagina: 0 }))
  })

  it('escribir rápido en la página 3 pide solo la página 0 con el texto final', async () => {
    montar()
    await conFilas()
    api.catalogoPagina.mockResolvedValue(pagina([otro], { pagina: 2, total: 60 }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await screen.findByText(/OTRO-077/)
    api.catalogoPagina.mockClear()

    await teclado().type(screen.getByLabelText(/buscar/i), 'lenovo')
    await pasarLaEspera()
    await waitFor(() => expect(api.catalogoPagina).toHaveBeenCalled())
    expect(api.catalogoPagina).toHaveBeenCalledTimes(1)
    for (const [consulta] of api.catalogoPagina.mock.calls) expect(consulta.pagina).toBe(0)
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ busqueda: 'lenovo', pagina: 0 }))
  })

  it('limpiar los filtros también vuelve a la página 0', async () => {
    montar('/catalogo?estado=CRITICO')
    await conFilas()
    api.catalogoPagina.mockResolvedValue(pagina([otro], { pagina: 1, total: 60 }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await screen.findByText(/OTRO-077/)
    api.catalogoPagina.mockClear()
    await teclado().click(within(screen.getByRole('search')).getByRole('button', { name: /limpiar filtros/i }))
    await pasarLaEspera()
    await waitFor(() => expect(api.catalogoPagina).toHaveBeenCalled())
    expect(api.catalogoPagina).toHaveBeenCalledTimes(1)
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ estado: '', pagina: 0 }))
  })

  it('quitar la categoría filtrada desde el panel de Categorías vuelve a la página 0', async () => {
    montar()
    await conFilas()
    await teclado().selectOptions(screen.getByLabelText('Categoría'), '1')
    await pasarLaEspera()
    api.catalogoPagina.mockResolvedValue(pagina([otro], { pagina: 1, total: 60 }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await screen.findByText(/OTRO-077/)
    api.catalogoPagina.mockClear()
    api.categorias.mockResolvedValue(CATEGORIAS.filter((c) => c.id !== 1))

    await teclado().click(screen.getByRole('button', { name: 'Categorías' }))
    await pasarLaEspera()
    await waitFor(() => expect(api.catalogoPagina).toHaveBeenCalled())
    expect(api.catalogoPagina).toHaveBeenCalledTimes(1)
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ categoria: '', pagina: 0 }))
  })

  it('limpiar los filtros pide en seguida, aunque el texto ya se hubiera pedido', async () => {
    montar()
    await conFilas()
    await teclado().type(screen.getByLabelText(/buscar/i), 'lenovo')
    await pasarLaEspera()
    await waitFor(() => expect(ultimaLlamada()).toEqual(expect.objectContaining({ busqueda: 'lenovo' })))
    api.catalogoPagina.mockClear()
    await teclado().click(within(screen.getByRole('search')).getByRole('button', { name: /limpiar filtros/i }))
    await act(async () => { await vi.advanceTimersByTimeAsync(50) })
    expect(api.catalogoPagina).toHaveBeenCalledTimes(1)
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ busqueda: '', pagina: 0 }))
  })

  it('una página vacía con productos en total vuelve a la página 0', async () => {
    montar()
    await conFilas()
    api.catalogoPagina.mockResolvedValueOnce(pagina([], { pagina: 1, total: 60 }))
    await teclado().click(screen.getByRole('button', { name: 'Siguiente' }))
    await waitFor(() => expect(ultimaLlamada()).toEqual(expect.objectContaining({ pagina: 0 })))
    expect(api.catalogoPagina).toHaveBeenCalledTimes(3)
    expect(await screen.findByText(/PC-001/)).toBeInTheDocument()
    expect(screen.queryByText(/ningún producto coincide/i)).not.toBeInTheDocument()
  })

  it('?estado=CRITICO filtra al entrar y deja el selector en «Stock bajo»', async () => {
    montar('/catalogo?estado=CRITICO')
    await conFilas()
    expect(api.catalogoPagina).toHaveBeenCalledTimes(1)
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ estado: 'CRITICO', pagina: 0 }))
    expect(screen.getByLabelText(/existencia/i)).toHaveValue('CRITICO')
  })

  it('?estado=basura se ignora y no se manda al servidor', async () => {
    montar('/catalogo?estado=basura')
    await conFilas()
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ estado: '' }))
    expect(screen.getByLabelText(/existencia/i)).toHaveValue('')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('?estado=toString (una propiedad heredada) tampoco vale', async () => {
    montar('/catalogo?estado=toString')
    await conFilas()
    expect(ultimaLlamada()).toEqual(expect.objectContaining({ estado: '' }))
  })
})
