/**
 * Pantalla P-03 · Catálogo.
 *
 * Lo que se prueba aquí es lo que decide qué ve quien vende: cuándo
 * aparece cada anotación de precio y cuándo no. No es cosmético. Un
 * vendedor que ofrece el crédito mirando una cifra a la que le falta el
 * impuesto se queda corto por ese importe, y esa es justamente la fila
 * que el RF-33 pide mostrar completa.
 *
 * Hasta ahora ninguna prueba miraba ninguna pantalla: las del proyecto
 * cubrían los servicios, y las páginas solo las revisaba una fotografía
 * tomada a mano antes de cada entrega.
 */
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation, useNavigate } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import Catalogo from './Catalogo.jsx'
import { api } from '../servicios/api.js'
import { guardarSesion } from '../servicios/sesion.js'
import { BEB, BEB_SIN_INC, CATEGORIAS, CEL, MON, PC, PROVEEDORES, fila, pagina } from '../prueba/productos.js'

vi.mock('../servicios/api.js', () => ({
  api: {
    catalogoPagina: vi.fn(),
    categorias: vi.fn(),
    proveedores: vi.fn(),
    editarProducto: vi.fn(),
    crearProducto: vi.fn(),
    producto: vi.fn(),
  },
  ErrorApi: class extends Error {},
  imagenAutenticada: vi.fn(async () => 'blob:simulada'),
}))

function montar() {
  return render(<MemoryRouter><Catalogo /></MemoryRouter>)
}

/**
 * Adelanta el reloj simulado dentro de act().
 *
 * La pantalla espera 300 ms antes de consultar, para no lanzar una
 * petición por pulsación. Sin el act() el avance provoca cambios de
 * estado fuera del control de React y el registro se llena de avisos
 * que después tapan los que sí importan.
 */
async function pasarLaEspera() {
  await act(async () => { await vi.advanceTimersByTimeAsync(400) })
}

/** Espera a que la tabla esté poblada. */
async function conFilas() {
  await pasarLaEspera()
  await waitFor(() => expect(screen.getByText('PC-001', { exact: false })).toBeInTheDocument())
}

describe('catálogo de productos', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
    api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
  })

  describe('el total con impuesto (RF-33)', () => {
    it('acompaña al precio cuando difiere de él', async () => {
      montar()
      await conFilas()
      // MON-001 está gravado al 19 % en las dos modalidades.
      expect(fila(screen, 'MON-001')).toHaveTextContent('609.875')
      expect(fila(screen, 'MON-001')).toHaveTextContent('634.270')
    })

    it('no se repite cuando el producto está excluido', async () => {
      montar()
      await conFilas()
      // CEL-002 está excluido en las dos: el total ES el precio, y
      // pintarlo debajo obligaría a comparar dos cifras para descubrir
      // que son la misma.
      expect(fila(screen, 'CEL-002')).not.toHaveTextContent('con IVA')
    })

    it('aparece solo en la modalidad gravada, no en las dos', async () => {
      montar()
      await conFilas()
      // PC-001 es el caso que el margen provoca por sí solo: excluido al
      // contado, gravado a crédito. El total con impuesto tiene que
      // salir una sola vez, en la columna de crédito.
      const f = fila(screen, 'PC-001')
      expect(f.textContent.match(/con IVA/g)).toHaveLength(1)
      expect(f).toHaveTextContent('3.123.750')
    })
  })

  describe('el impuesto al consumo', () => {
    it('un producto con INC dice «con INC 8 %» en contado y en crédito, y nunca «con IVA»', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([PC, BEB]))
      montar()
      await conFilas()
      const f = fila(screen, 'BEB-004')
      expect(f.textContent.match(/con INC 8 %/g)).toHaveLength(2)
      expect(f).toHaveTextContent(/con INC 8 % .*10\.800/)
      expect(f).toHaveTextContent(/con INC 8 % .*11\.340/)
      expect(f).not.toHaveTextContent('con IVA')
    })

    it('con el interruptor apagado (INC con tarifa 0) no hay anotación de impuesto', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([PC, BEB_SIN_INC]))
      montar()
      await conFilas()
      const f = fila(screen, 'BEB-004')
      expect(f).not.toHaveTextContent(/con (INC|IVA)/)
    })
  })

  describe('el aviso de cruce del umbral', () => {
    it('señala el producto que cambia de tratamiento al dar crédito', async () => {
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).toHaveTextContent('cruza el umbral')
    })

    it('no señala a los demás', async () => {
      montar()
      await conFilas()
      expect(fila(screen, 'CEL-002')).not.toHaveTextContent('cruza el umbral')
      expect(fila(screen, 'MON-001')).not.toHaveTextContent('cruza el umbral')
    })

    it('avisa de la cercanía al umbral, que es distinto de cruzarlo', async () => {
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).toHaveTextContent('cerca del umbral')
      expect(fila(screen, 'CEL-002')).not.toHaveTextContent('cerca del umbral')
    })
  })

  describe('el aviso de impuestos sin configurar (ADR-0024)', () => {
    // Una empresa responsable de IVA con un producto sin regla: el
    // tratamiento llega vacío, la tarifa en cero y el total igual al
    // precio, que es lo que la base devuelve.
    const SIN_REGLA = {
      ...CEL, productoId: 9, codigo: 'SRV-009', nombre: 'Servicio técnico',
      tratamientoIva: null, tarifaContado: 0, tributacionSinConfigurar: 1,
      cercaUmbral: 0,
    }

    it('dice que los impuestos no están configurados', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([PC, SIN_REGLA]))
      montar()
      await conFilas()
      expect(fila(screen, 'SRV-009')).toHaveTextContent('Impuestos sin configurar')
    })

    it('no dice ni sugiere que el producto no se pueda vender', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([PC, SIN_REGLA]))
      montar()
      await conFilas()
      // Se vende al precio: el aviso informa, no bloquea. El precio sigue ahí.
      expect(fila(screen, 'SRV-009')).toHaveTextContent('744.000')
      expect(screen.queryByText(/no se puede vender|no puede vender|no podrás vender/i))
        .not.toBeInTheDocument()
    })

    it('la leyenda explica la consecuencia con palabras', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([PC, SIN_REGLA]))
      montar()
      await conFilas()
      // El título de una insignia no llega al teclado ni al tacto: lo que
      // pasa con el producto tiene que estar escrito en la página.
      expect(screen.getByText(/se vende al precio, sin impuesto/i)).toBeInTheDocument()
    })

    it('quien vende no ve ni la insignia ni la leyenda', async () => {
      // Configurar los impuestos es del administrador: un aviso que quien
      // vende no puede atender solo le estorba delante del cliente.
      guardarSesion({ token: 't', nombre: 'Ana', rol: 'VENDEDOR' })
      api.catalogoPagina.mockResolvedValue(pagina([PC, SIN_REGLA]))
      montar()
      await conFilas()
      expect(fila(screen, 'SRV-009')).toBeInTheDocument()
      expect(screen.queryByText('Impuestos sin configurar')).not.toBeInTheDocument()
      expect(screen.queryByText(/se vende al precio, sin impuesto/i)).not.toBeInTheDocument()
    })

    it('no aparece en los productos que sí tienen su impuesto resuelto', async () => {
      montar()
      await conFilas()
      expect(screen.queryByText('Impuestos sin configurar')).not.toBeInTheDocument()
      expect(screen.queryByText(/se vende al precio, sin impuesto/i)).not.toBeInTheDocument()
    })
  })

  describe('la base de cálculo (RF-32)', () => {
    it('se anota cuando el margen va sobre el precio de venta', async () => {
      montar()
      await conFilas()
      expect(fila(screen, 'MON-001')).toHaveTextContent('sobre el precio')
    })

    it('se calla cuando va sobre el costo, que es lo corriente', async () => {
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).not.toHaveTextContent('sobre el precio')
    })

    it('y la leyenda explica qué significa esa ausencia', async () => {
      montar()
      await conFilas()
      // Sin la leyenda, la anotación no se puede interpretar: quien no la
      // vea en una fila no sabe si allí se aplicó la otra base o si
      // nadie la anotó.
      expect(screen.getByText(/recargo sobre el costo/i)).toBeInTheDocument()
    })

    it('la leyenda no se queda sola cuando no hay productos', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([]))
      montar()
      await pasarLaEspera()
      await waitFor(() => expect(screen.getByText(/catálogo está vacío/i)).toBeInTheDocument())
      expect(screen.queryByText(/recargo sobre el costo/i)).not.toBeInTheDocument()
    })
  })

  describe('los filtros (RF-16)', () => {
    // O-4: la etiqueta envolvía el <select>, y Chromium sumaba al nombre la opción elegida («Categoría Todas»):
    // getByLabel('Categoría', { exact: true }) no lo encontraba (jsdom no calcula así el nombre). Cada filtro
    // va fuera de su etiqueta y se asocia con for/id, como en Campo.
    it('cada filtro tiene su etiqueta asociada con for/id, sin el control dentro', async () => {
      montar()
      await conFilas()
      const busqueda = screen.getByRole('search')
      for (const nombre of ['Buscar por nombre, código o SKU', 'Categoría', 'Proveedor', 'Existencia']) {
        const control = within(busqueda).getByLabelText(nombre)
        expect(control.id).not.toBe('')
        expect(control.closest('label')).toBeNull()
        expect(busqueda.querySelector(`label[for="${CSS.escape(control.id)}"]`)).toHaveTextContent(nombre)
      }
    })

    it('no consulta una vez por pulsación', async () => {
      const teclado = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
      montar()
      await conFilas()
      api.catalogoPagina.mockClear()

      await teclado.type(screen.getByLabelText(/buscar/i), 'lenovo')
      // Cinco letras y, con la espera, una sola consulta.
      await pasarLaEspera()
      await waitFor(() => expect(api.catalogoPagina).toHaveBeenCalledTimes(1))
      expect(api.catalogoPagina).toHaveBeenLastCalledWith(
        expect.objectContaining({ busqueda: 'lenovo' }))
    })

    it('el estado de existencia llega al servidor, no se filtra en el navegador',
      async () => {
        const teclado = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
        montar()
        await conFilas()
        api.catalogoPagina.mockClear()

        await teclado.selectOptions(screen.getByLabelText(/existencia/i), 'AGOTADO')
        await pasarLaEspera()
        await waitFor(() => expect(api.catalogoPagina).toHaveBeenLastCalledWith(
          expect.objectContaining({ estado: 'AGOTADO' })))
      })
  })

  describe('lo que ve cada rol', () => {
    it('un administrador puede editar', async () => {
      montar()
      await conFilas()
      expect(screen.getAllByRole('button', { name: /^editar /i }).length).toBeGreaterThan(0)
    })

    it('un vendedor no', async () => {
      guardarSesion({ token: 't', nombre: 'Ana', rol: 'VENDEDOR' })
      montar()
      await conFilas()
      // Cualquier botón cuyo nombre empiece por «Editar» (el nombre incluye el
      // producto) y la columna de acciones: ninguno para quien vende.
      expect(screen.queryAllByRole('button', { name: /^editar/i })).toHaveLength(0)
      expect(screen.queryByRole('columnheader', { name: /acciones/i })).not.toBeInTheDocument()
    })
  })

  describe('el costo y los proveedores son del administrador', () => {
    // La API ya no manda costo ni proveedor a quien vende; estos casos
    // comprueban que la pantalla tampoco los pida ni deje un hueco.
    const paraVenta = ({ costo: _costo, proveedorId: _id, proveedor: _nombre, ...resto }) => resto

    beforeEach(() => {
      guardarSesion({ token: 't', nombre: 'Ana', rol: 'VENDEDOR' })
      api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON].map(paraVenta)))
      api.proveedores.mockRejectedValue(new Error('403'))
    })

    it('un vendedor no pide los proveedores y aun así ve categorías y productos',
      async () => {
        montar()
        await conFilas()
        expect(api.proveedores).not.toHaveBeenCalled()
        expect(api.categorias).toHaveBeenCalled()
        // Las categorías llenan su selector aunque los proveedores no se
        // pidan: antes iban en la misma promesa y una sola rechazada
        // vaciaba las dos.
        expect(screen.getByRole('option', { name: 'Monitores' })).toBeInTheDocument()
        expect(fila(screen, 'PC-001')).toBeInTheDocument()
      })

    it('un vendedor no ve la columna de costo ni el filtro de proveedor', async () => {
      montar()
      await conFilas()
      expect(screen.queryByRole('columnheader', { name: 'Costo' })).not.toBeInTheDocument()
      expect(screen.queryByLabelText(/proveedor/i)).not.toBeInTheDocument()
      expect(screen.getAllByRole('columnheader')).toHaveLength(7)
      // El nombre del producto es ahora la cabecera de su fila (th), no una celda (td).
      expect(fila(screen, 'PC-001').querySelectorAll('td')).toHaveLength(6)
      expect(within(fila(screen, 'PC-001')).getAllByRole('rowheader')).toHaveLength(1)
      expect(fila(screen, 'PC-001')).not.toHaveTextContent('2.100.000')
    })

    it('un administrador sí los pide, y ve el costo y el filtro', async () => {
      guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
      api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
      api.proveedores.mockResolvedValue(PROVEEDORES)
      montar()
      await conFilas()
      expect(api.proveedores).toHaveBeenCalled()
      expect(screen.getByRole('columnheader', { name: 'Costo' })).toBeInTheDocument()
      expect(screen.getAllByRole('columnheader')).toHaveLength(10)
      expect(screen.getByLabelText(/proveedor/i)).toBeInTheDocument()
      expect(fila(screen, 'PC-001')).toHaveTextContent('2.100.000')
    })

    it('un vendedor no puede crear productos', async () => {
      montar()
      await conFilas()
      expect(screen.queryByRole('button', { name: 'Nuevo producto' })).not.toBeInTheDocument()
    })

    it('un administrador crea un producto: vuelve a la página 0 y el total sube en 1', async () => {
      vi.useRealTimers()
      const teclado = userEvent.setup()
      guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
      // Estando en la página 2 de 2 (total 30, de a 25): la lista se recarga desde la 0 con el producto nuevo y un total más.
      api.catalogoPagina.mockResolvedValue(pagina([CEL], { pagina: 0, total: 30 }))
      api.proveedores.mockResolvedValue(PROVEEDORES)
      api.crearProducto.mockResolvedValue(PC)
      montar()
      await screen.findByText(/CEL-002/)
      await screen.findByRole('option', { name: PROVEEDORES[0].razonSocial })
      api.catalogoPagina.mockResolvedValue(pagina([CEL], { pagina: 1, total: 30 }))
      await teclado.click(screen.getByRole('button', { name: 'Siguiente' }))
      await waitFor(() => expect(api.catalogoPagina).toHaveBeenLastCalledWith(
        expect.objectContaining({ pagina: 1 })))

      await teclado.click(screen.getByRole('button', { name: 'Nuevo producto' }))
      const panel = screen.getByRole('dialog', { name: 'Nuevo producto' })
      await teclado.type(within(panel).getByLabelText('Nombre'), PC.nombre)
      await teclado.selectOptions(within(panel).getByLabelText('Categoría'), '1')
      await teclado.selectOptions(within(panel).getByLabelText('Proveedor'), '1')
      await teclado.type(within(panel).getByLabelText('Código'), PC.codigo)
      await teclado.type(within(panel).getByLabelText('Costo'), '2100000')
      await teclado.type(within(panel).getByLabelText('% de ganancia de contado'), '20')
      api.catalogoPagina.mockResolvedValue(pagina([PC, CEL], { pagina: 0, total: 31 }))
      await teclado.click(within(panel).getByRole('button', { name: 'Crear producto' }))

      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
      expect(await screen.findByText('31 productos')).toBeInTheDocument()
      expect(api.catalogoPagina).toHaveBeenLastCalledWith(expect.objectContaining({ pagina: 0 }))
      expect(fila(screen, 'PC-001')).toHaveTextContent('2.520.000')
      expect(fila(screen, 'CEL-002')).toBeInTheDocument()
    })

    it('un vendedor no ve la columna de margen', async () => {
      montar()
      await conFilas()
      expect(screen.queryByRole('columnheader', { name: 'Ganancia' })).not.toBeInTheDocument()
      expect(screen.queryByText(/falta el precio de venta/i)).not.toBeInTheDocument()
      expect(fila(screen, 'PC-001')).not.toHaveTextContent('20,00')
    })

    it('un administrador ve el margen de contado y el de crédito si difiere', async () => {
      guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
      api.catalogoPagina.mockResolvedValue(pagina([PC, { ...CEL, margenCredito: 20 }]))
      api.proveedores.mockResolvedValue(PROVEEDORES)
      montar()
      await conFilas()
      expect(screen.getByRole('columnheader', { name: 'Ganancia' })).toBeInTheDocument()
      // Lo que lee el usuario dice «ganancia»; «margen» queda solo en los identificadores.
      expect(document.body.textContent).not.toMatch(/margen/i)
      expect(fila(screen, 'PC-001')).toHaveTextContent('20,00 %')
      expect(fila(screen, 'PC-001')).toHaveTextContent('a crédito 25,00 %')
      expect(fila(screen, 'CEL-002')).toHaveTextContent('20,00 %')
      expect(fila(screen, 'CEL-002')).not.toHaveTextContent('a crédito')
    })

    it('un margen negativo se ve negativo', async () => {
      guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
      api.catalogoPagina.mockResolvedValue(pagina([{ ...PC, margenContado: -10 }]))
      api.proveedores.mockResolvedValue(PROVEEDORES)
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).toHaveTextContent('-10,00 %')
    })

    it('sin precio dice que falta, en vez de un margen de cero', async () => {
      guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
      api.catalogoPagina.mockResolvedValue(pagina([{
        ...PC, precioContado: null, precioCredito: null, totalContado: null, totalCredito: null,
        margenContado: null, margenCredito: null, cruzaUmbralEnCredito: 0, cercaUmbral: 0,
        baseContado: null, baseCredito: null,
      }]))
      api.proveedores.mockResolvedValue(PROVEEDORES)
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).toHaveTextContent('Falta el precio de venta')
      expect(fila(screen, 'PC-001')).not.toHaveTextContent('0,00 %')
      // Sin precio tampoco hay nada «escrito».
      expect(fila(screen, 'PC-001')).not.toHaveTextContent('precio escrito')
    })

    it('un precio escrito se anota, y la leyenda dice qué significa', async () => {
      guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
      api.catalogoPagina.mockResolvedValue(pagina([
        { ...PC, baseContado: null, precioFijoContado: 2500000, precioContado: 2500000 },
      ]))
      montar()
      await conFilas()
      expect(fila(screen, 'PC-001')).toHaveTextContent('precio escrito')
      expect(screen.getByText(/se venden a esa cifra aunque cambie el costo/i)).toBeInTheDocument()
    })

    it('a quien vende la leyenda le explica el precio escrito sin nombrar el costo', async () => {
      api.catalogoPagina.mockResolvedValue(pagina([
        { ...PC, baseContado: null, precioFijoContado: 2500000, precioContado: 2500000 },
      ]))
      montar()
      await conFilas()
      expect(screen.getByText(/«precio escrito» indica que el producto se vende a esa cifra/i))
        .toBeInTheDocument()
      expect(screen.queryByText(/costo/i)).not.toBeInTheDocument()
    })

    it('si los proveedores fallan, el administrador conserva las categorías', async () => {
      guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
      api.catalogoPagina.mockResolvedValue(pagina([PC, CEL, MON]))
      montar()
      await conFilas()
      expect(screen.getByRole('option', { name: 'Monitores' })).toBeInTheDocument()
    })
  })

  it('tras guardar una edición, la fila guarda la versión nueva y la siguiente edición la manda', async () => {
    const teclado = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    api.editarProducto.mockResolvedValue({ ...PC, nombre: 'Portátil editado', version: 4 })
    montar()
    await conFilas()

    await teclado.click(within(fila(screen, 'PC-001')).getByRole('button', { name: /editar/i }))
    await teclado.click(screen.getByRole('button', { name: /guardar/i }))
    await waitFor(() => expect(api.editarProducto).toHaveBeenCalledTimes(1))
    expect(api.editarProducto.mock.calls[0][1].version).toBe(3)
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())

    await teclado.click(within(fila(screen, 'PC-001')).getByRole('button', { name: /editar/i }))
    await teclado.click(screen.getByRole('button', { name: /guardar/i }))
    await waitFor(() => expect(api.editarProducto).toHaveBeenCalledTimes(2))
    expect(api.editarProducto.mock.calls[1][1].version).toBe(4)
  })

  it('si se trajeron los datos actuales y luego se cancela, la fila muestra los actuales y no los viejos', async () => {
    const teclado = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    api.editarProducto.mockRejectedValue(Object.assign(
      new Error('Otra persona modificó este producto.'),
      { estado: 409, tipo: 'urn:sgip:producto-cambio' }))
    api.producto.mockResolvedValue({ ...PC, nombre: 'Portátil del servidor', version: 4 })
    montar()
    await conFilas()
    await teclado.click(within(fila(screen, 'PC-001')).getByRole('button', { name: /editar/i }))
    await teclado.click(screen.getByRole('button', { name: /guardar/i }))
    await teclado.click(await screen.findByRole('button', { name: /ver los datos actuales/i }))
    const dialogo = screen.getByRole('dialog')
    await waitFor(() => expect(within(dialogo).getByLabelText(/nombre/i)).toHaveValue('Portátil del servidor'))

    await teclado.click(screen.getByRole('button', { name: /cancelar/i }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(fila(screen, 'PC-001')).toHaveTextContent('Portátil del servidor')
    expect(fila(screen, 'PC-001')).not.toHaveTextContent('Portátil Lenovo V15')
    // La siguiente edición parte de la versión nueva, no de la que dio el 409.
    await teclado.click(within(fila(screen, 'PC-001')).getByRole('button', { name: /editar/i }))
    await teclado.click(screen.getByRole('button', { name: /guardar/i }))
    await waitFor(() => expect(api.editarProducto).toHaveBeenCalledTimes(2))
    expect(api.editarProducto.mock.calls[1][1].version).toBe(4)
  })

  it('un fallo del servidor se dice, no se queda en una tabla vacía', async () => {
    api.catalogoPagina.mockRejectedValue(new Error('El servidor no respondió.'))
    montar()
    await pasarLaEspera()
    await waitFor(() => expect(screen.getByRole('alert'))
      .toHaveTextContent('El servidor no respondió.'))
  })

  it('que fallen los selectores no tapa el catálogo', async () => {
    api.categorias.mockRejectedValue(new Error('sin categorías'))
    api.proveedores.mockRejectedValue(new Error('sin proveedores'))
    montar()
    await conFilas()
    expect(fila(screen, 'PC-001')).toBeInTheDocument()
  })
})


describe('el aviso de costo pendiente (producto nuevo de la caja)', () => {
  // Un producto creado al vender nace con un costo provisional de 1 peso: hasta que el
  // administrador registre el verdadero, su ganancia no significa nada.
  const PROVISIONAL = { ...CEL, productoId: 7, codigo: 'RAP-1', nombre: 'Llave rápida', costoProvisional: true, costo: 1 }

  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    api.catalogoPagina.mockResolvedValue(pagina([PC, PROVISIONAL]))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
  })

  it('catalogoAvisaCostoPendienteSoloAlAdministrador: el administrador lo ve en el producto marcado y en ningún otro', async () => {
    guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
    montar()
    await act(async () => { await vi.advanceTimersByTimeAsync(400) })
    await waitFor(() => expect(screen.getByText('RAP-1', { exact: false })).toBeInTheDocument())
    expect(fila(screen, 'RAP-1')).toHaveTextContent('Costo pendiente de registrar')
    expect(fila(screen, 'PC-001')).not.toHaveTextContent('Costo pendiente de registrar')
  })

  it('el vendedor no lo ve: no ve costos y el servidor ni siquiera manda la marca', async () => {
    guardarSesion({ token: 't', nombre: 'Luis', rol: 'VENDEDOR' })
    montar()
    await act(async () => { await vi.advanceTimersByTimeAsync(400) })
    await waitFor(() => expect(screen.getByText('RAP-1', { exact: false })).toBeInTheDocument())
    expect(screen.queryByText(/costo pendiente de registrar/i)).not.toBeInTheDocument()
  })
})

describe('el proveedor reservado «Sin proveedor»', () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Jesús Manuel', rol: 'ADMINISTRADOR' })
    api.categorias.mockResolvedValue(CATEGORIAS)
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
  })

  const RESERVADO = { id: 9, razonSocial: 'Sin proveedor', nit: 'SIN-PROVEEDOR' }
  const HUERFANO = { ...CEL, productoId: 4, codigo: 'HUE-004', nombre: 'Cable suelto',
    proveedorId: 9, proveedor: 'Sin proveedor' }

  it('catalogoMarcaYFiltraSinProveedor', async () => {
    const teclado = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    api.proveedores.mockResolvedValue([...PROVEEDORES, RESERVADO])
    api.catalogoPagina.mockResolvedValue(pagina([PC, HUERFANO]))
    montar()
    await conFilas()

    // La pastilla solo la lleva el producto del proveedor reservado.
    expect(within(fila(screen, 'HUE-004')).getByText('Sin proveedor')).toHaveClass('insignia')
    expect(fila(screen, 'PC-001')).not.toHaveTextContent('Sin proveedor')

    // El filtro de proveedor ya ofrece «Sin proveedor» y manda su id.
    api.catalogoPagina.mockClear()
    await teclado.selectOptions(screen.getByLabelText(/proveedor/i), '9')
    await pasarLaEspera()
    await waitFor(() => expect(api.catalogoPagina).toHaveBeenCalledWith(
      expect.objectContaining({ proveedor: '9' })))
  })

  it('quien vende no ve la pastilla porque no recibe los proveedores', async () => {
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'VENDEDOR' })
    api.proveedores.mockRejectedValue(new Error('403'))
    api.catalogoPagina.mockResolvedValue(pagina([HUERFANO]))
    montar()
    await pasarLaEspera()
    await waitFor(() => expect(screen.getByText('HUE-004', { exact: false })).toBeInTheDocument())
    expect(fila(screen, 'HUE-004')).not.toHaveTextContent('Sin proveedor')
  })
})

describe('la búsqueda que llega por la dirección (?busqueda=)', () => {
  function IrA({ destino, etiqueta }) {
    const navegar = useNavigate()
    return <button type="button" onClick={() => navegar(destino)}>{etiqueta}</button>
  }

  function montarEn(entrada) {
    return render(
      <MemoryRouter initialEntries={[entrada]}>
        <IrA destino="/catalogo?busqueda=perno" etiqueta="Ir a pernos" />
        <IrA destino="/catalogo?busqueda=%20%20%20" etiqueta="Ir a blanco" />
        <Catalogo />
      </MemoryRouter>,
    )
  }

  const usuario = () => userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  const campo = () => screen.getByLabelText('Buscar por nombre, código o SKU')

  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'ADMINISTRADOR' })
    api.catalogoPagina.mockResolvedValue(pagina([PC]))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
  })

  it('abierto con ?busqueda=tornillo, el campo vale «tornillo» y la consulta sale con ese texto', async () => {
    montarEn('/catalogo?busqueda=tornillo')
    await pasarLaEspera()

    expect(campo()).toHaveValue('tornillo')
    expect(api.catalogoPagina).toHaveBeenCalledWith(expect.objectContaining({ busqueda: 'tornillo' }))
  })

  it('si el parámetro cambia sin desmontar la pantalla, el campo y la consulta lo siguen', async () => {
    montarEn('/catalogo?busqueda=tornillo')
    await pasarLaEspera()

    await usuario().click(screen.getByRole('button', { name: 'Ir a pernos' }))
    await pasarLaEspera()

    expect(campo()).toHaveValue('perno')
    expect(api.catalogoPagina).toHaveBeenLastCalledWith(expect.objectContaining({ busqueda: 'perno' }))
  })

  it('recorta los espacios y limita el texto a 100 caracteres', async () => {
    montarEn(`/catalogo?busqueda=${encodeURIComponent(`  ${'a'.repeat(150)}  `)}`)
    await pasarLaEspera()

    expect(campo()).toHaveValue('a'.repeat(100))
  })

  it('un parámetro en blanco deja el campo vacío', async () => {
    montarEn('/catalogo?busqueda=tornillo')
    await pasarLaEspera()

    await usuario().click(screen.getByRole('button', { name: 'Ir a blanco' }))
    await pasarLaEspera()

    expect(campo()).toHaveValue('')
  })

  it('escribir en el campo del catálogo no toca la dirección', async () => {
    let ubicacion
    function Espia() { ubicacion = useLocation(); return null }
    render(
      <MemoryRouter initialEntries={['/catalogo?busqueda=tornillo']}>
        <Espia />
        <Catalogo />
      </MemoryRouter>,
    )
    await pasarLaEspera()

    await usuario().type(campo(), 'x')

    expect(campo()).toHaveValue('tornillox')
    expect(ubicacion.search).toBe('?busqueda=tornillo')
  })
})

describe('el alta que llega por la dirección (?nuevo=1)', () => {
  let ubicacion
  function Espia() { ubicacion = useLocation(); return null }
  function montarEn(entrada, rol = 'ADMINISTRADOR') {
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Ana', rol })
    return render(
      <MemoryRouter initialEntries={[entrada]}>
        <Espia />
        <Catalogo />
      </MemoryRouter>,
    )
  }

  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    api.catalogoPagina.mockResolvedValue(pagina([PC]))
    api.categorias.mockResolvedValue(CATEGORIAS)
    api.proveedores.mockResolvedValue(PROVEEDORES)
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
  })

  it('abre «Nuevo producto» y quita solo `nuevo`, conservando los demás parámetros', async () => {
    montarEn('/catalogo?nuevo=1&busqueda=tornillo&estado=CRITICO')
    await pasarLaEspera()

    expect(screen.getByRole('dialog', { name: 'Nuevo producto' })).toBeInTheDocument()
    expect(ubicacion.search).toBe('?busqueda=tornillo&estado=CRITICO')
    expect(screen.getByLabelText('Buscar por nombre, código o SKU')).toHaveValue('tornillo')
  })

  it('sin otros parámetros la dirección queda limpia', async () => {
    montarEn('/catalogo?nuevo=1')
    await pasarLaEspera()

    expect(screen.getByRole('dialog', { name: 'Nuevo producto' })).toBeInTheDocument()
    expect(ubicacion.search).toBe('')
  })

  it('una segunda visita a ?nuevo=1 con la pantalla ya abierta vuelve a abrir el alta, y el diálogo toma el foco', async () => {
    function Ir() {
      const navegar = useNavigate()
      return <button type="button" onClick={() => navegar('/catalogo?nuevo=1')}>Ir a nuevo</button>
    }
    sessionStorage.clear()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'ADMINISTRADOR' })
    render(<MemoryRouter initialEntries={['/catalogo']}><Ir /><Catalogo /></MemoryRouter>)
    await pasarLaEspera()
    for (let i = 0; i < 2; i++) {
      await userEvent.setup({ advanceTimers: vi.advanceTimersByTime }).click(screen.getByRole('button', { name: 'Ir a nuevo' }))
      const dialogo = await screen.findByRole('dialog', { name: 'Nuevo producto' })
      expect(dialogo.contains(document.activeElement)).toBe(true)
      await userEvent.setup({ advanceTimers: vi.advanceTimersByTime }).keyboard('{Escape}')
      await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Nuevo producto' })).not.toBeInTheDocument())
    }
  })

  it('quien no es administrador no abre el alta, pero la dirección también se limpia', async () => {
    montarEn('/catalogo?nuevo=1', 'VENDEDOR')
    await pasarLaEspera()

    expect(screen.queryByRole('dialog', { name: 'Nuevo producto' })).not.toBeInTheDocument()
    expect(ubicacion.search).toBe('')
  })
})
