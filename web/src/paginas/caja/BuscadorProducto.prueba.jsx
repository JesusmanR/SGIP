import { StrictMode } from 'react'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { BusquedaAgotada, productoPorCodigo, productosPorTexto } from '../../servicios/api/caja.js'
import { PINTURA, PRODUCTOS as PRODUCTOS_DE_PRUEBA, SIN_PRECIO, TORNILLO, prepararApi } from './ayuda.js'
import { PESOS } from '../../servicios/formato.js'
import BuscadorProducto from './BuscadorProducto.jsx'

vi.mock('../../servicios/api/caja.js')

const alAgregar = vi.fn()
const campo = () => screen.getByLabelText(/buscar producto/i)

// Las pruebas de Enter y de «buscar por nombre» no cuentan con la cuadrícula inicial: el campo vacío (`''`) no
// devuelve productos y las respuestas «de una vez» se reservan para las búsquedas con texto.
let porVenir = []
const proximaBusqueda = (respuesta) => porVenir.push(respuesta)
const conTexto = () => productosPorTexto.mock.calls.filter((c) => c[0] !== '')
beforeEach(() => {
  vi.resetAllMocks()
  prepararApi()
  porVenir = []
  const porNombre = productosPorTexto.getMockImplementation()
  productosPorTexto.mockImplementation(async (texto) => {
    if (texto === '') return []
    return porVenir.length > 0 ? porVenir.shift()(texto) : porNombre(texto)
  })
})
afterEach(() => {
  delete window.BarcodeDetector
  delete navigator.mediaDevices
})

const montar = () => render(<BuscadorProducto alAgregar={alAgregar} />)
const montarConCuadricula = () => render(<BuscadorProducto alAgregar={alAgregar} conCuadricula />)

describe('buscador de producto', () => {
  it('Enter con un código lo busca por código, lo agrega y deja el campo limpio y con el foco', async () => {
    montar()
    await userEvent.type(campo(), '7701234567890{Enter}')
    expect(productoPorCodigo).toHaveBeenCalledWith('7701234567890')
    await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO))
    expect(campo()).toHaveValue('')
    expect(campo()).toHaveFocus()
  })

  it('dos Enter seguidos con una respuesta lenta no pierden ningún código: se vacía el campo al instante y se procesan en orden', async () => {
    let soltarPrimero
    productoPorCodigo.mockImplementationOnce(() => new Promise((resolver) => { soltarPrimero = () => resolver(TORNILLO) }))
    productoPorCodigo.mockImplementationOnce(async () => PINTURA)
    montar()
    await userEvent.type(campo(), '7701234567890{Enter}7709990001112{Enter}')
    // El segundo código ya se leyó entero y el campo quedó vacío, aunque el primero siga buscándose.
    expect(campo()).toHaveValue('')
    expect(productoPorCodigo).toHaveBeenCalledTimes(1)
    soltarPrimero()
    await waitFor(() => expect(alAgregar).toHaveBeenCalledTimes(2))
    expect(productoPorCodigo.mock.calls.map((c) => c[0])).toEqual(['7701234567890', '7709990001112'])
    expect(alAgregar.mock.calls.map((c) => c[0])).toEqual([TORNILLO, PINTURA])
  })

  it('un código desconocido sigue a la vista, con su código, aunque otro escaneo llegue detrás', async () => {
    montar()
    await userEvent.type(campo(), '000{Enter}7709990001112{Enter}')
    await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(PINTURA))
    expect(screen.getByText(/no encontramos ese código: 000/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /buscar por nombre/i })).toBeInTheDocument()
    // Se atiende (o se descarta) a propósito, no se borra solo.
    await userEvent.click(screen.getByRole('button', { name: /descartar el código 000/i }))
    expect(screen.queryByText(/no encontramos ese código/i)).not.toBeInTheDocument()
  })

  it('un código que no se pudo consultar (tiempo agotado) queda a la vista, la cola sigue y se puede reintentar', async () => {
    productoPorCodigo.mockRejectedValueOnce(new BusquedaAgotada())
    montar()
    await userEvent.type(campo(), '111{Enter}7709990001112{Enter}')
    await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(PINTURA))
    expect(screen.getByText(/no se pudo consultar el código 111/i)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /reintentar el código 111/i }))
    await waitFor(() => expect(productoPorCodigo).toHaveBeenCalledTimes(3))
    expect(productoPorCodigo).toHaveBeenLastCalledWith('111')
    expect(screen.queryByText(/no se pudo consultar el código 111/i)).not.toBeInTheDocument()
  })

  it('varios códigos desconocidos se listan todos', async () => {
    montar()
    await userEvent.type(campo(), '111{Enter}222{Enter}')
    expect(await screen.findByText(/no encontramos ese código: 111/i)).toBeInTheDocument()
    expect(await screen.findByText(/no encontramos ese código: 222/i)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /crear producto/i })).not.toBeInTheDocument()
  })

  it('avisa a la pantalla cuántos escaneos siguen pendientes', async () => {
    const alCambiarPendientes = vi.fn()
    let soltar
    productoPorCodigo.mockImplementationOnce(() => new Promise((resolver) => { soltar = () => resolver(TORNILLO) }))
    render(<BuscadorProducto alAgregar={alAgregar} alCambiarPendientes={alCambiarPendientes} />)
    await userEvent.type(campo(), '7701234567890{Enter}')
    expect(alCambiarPendientes).toHaveBeenLastCalledWith(1)
    soltar()
    await waitFor(() => expect(alCambiarPendientes).toHaveBeenLastCalledWith(0))
  })

  it('un código que no existe dice «No encontramos ese código» y solo ofrece buscar por nombre: nada crea productos', async () => {
    montar()
    await userEvent.type(campo(), '000{Enter}')
    expect(await screen.findByText(/no encontramos ese código/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /buscar por nombre/i })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /crear/i })).not.toBeInTheDocument()
    expect(screen.queryByText(/requiere administrador/i)).not.toBeInTheDocument()
  })

  describe('lo que no es un código se busca por nombre sin otro clic', () => {
    it('un nombre muestra los productos que coinciden, con una línea neutra y sin la advertencia', async () => {
      montar()
      await userEvent.type(campo(), 'pintura{Enter}')
      expect(await screen.findByRole('button', { name: 'Agregar Pintura blanca' })).toBeInTheDocument()
      expect(productoPorCodigo).toHaveBeenCalledWith('pintura')
      expect(productosPorTexto).toHaveBeenCalledWith('pintura')
      expect(screen.getByText('No es un código; estos productos coinciden con "pintura".')).toBeInTheDocument()
      expect(screen.queryByText(/no encontramos ese código/i)).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /crear producto/i })).not.toBeInTheDocument()
    })

    it('el botón «Buscar» hace lo mismo que Enter', async () => {
      montar()
      await userEvent.type(campo(), 'pintura')
      await userEvent.click(screen.getByRole('button', { name: /^buscar$/i }))
      expect(await screen.findByRole('button', { name: 'Agregar Pintura blanca' })).toBeInTheDocument()
    })

    it('cada resultado se agrega, quita la línea neutra y devuelve el foco al buscador', async () => {
      montar()
      await userEvent.type(campo(), 'pintura{Enter}')
      await userEvent.click(await screen.findByRole('button', { name: 'Agregar Pintura blanca' }))
      expect(alAgregar).toHaveBeenCalledWith(PINTURA)
      expect(screen.queryByText(/no es un código/i)).not.toBeInTheDocument()
      expect(campo()).toHaveFocus()
    })

    it('los resultados se pueden descartar', async () => {
      montar()
      await userEvent.type(campo(), 'pintura{Enter}')
      await screen.findByRole('button', { name: 'Agregar Pintura blanca' })
      await userEvent.click(screen.getByRole('button', { name: /descartar los resultados de pintura/i }))
      expect(screen.queryByText(/no es un código/i)).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: 'Agregar Pintura blanca' })).not.toBeInTheDocument()
    })

    it('si tampoco hay productos con ese nombre, avisa «No encontramos ese código» y sigue ofreciendo buscar, sin crear', async () => {
      montar()
      await userEvent.type(campo(), '000{Enter}')
      expect(await screen.findByText(/no encontramos ese código: 000/i)).toBeInTheDocument()
      expect(productosPorTexto).toHaveBeenCalledWith('000')
      expect(screen.queryByText(/no es un código/i)).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /crear producto/i })).not.toBeInTheDocument()
      await userEvent.click(screen.getByRole('button', { name: /descartar el código 000/i }))
      expect(screen.queryByText(/no encontramos ese código/i)).not.toBeInTheDocument()
    })

    it('si la búsqueda por nombre falla, queda la advertencia del código para atenderla a mano', async () => {
      proximaBusqueda(() => Promise.reject(new Error('Se cayó')))
      montar()
      await userEvent.type(campo(), 'pintura{Enter}')
      expect(await screen.findByText(/no encontramos ese código: pintura/i)).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /buscar por nombre el código pintura/i })).toBeInTheDocument()
    })

    it('un código que existe se agrega al instante y no pide ninguna búsqueda por nombre', async () => {
      montar()
      await userEvent.type(campo(), '7701234567890{Enter}')
      await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO))
      expect(conTexto()).toHaveLength(0)
    })

    it('dos códigos desconocidos con la primera búsqueda en vuelo: ninguno se pierde (resultados o advertencia)', async () => {
      let soltarAlfa
      productosPorTexto.mockImplementation(async (texto) => {
        if (texto === 'alfa') return new Promise((resolver) => { soltarAlfa = resolver })
        return PRODUCTOS_DE_PRUEBA.filter((p) => p.nombre.toLowerCase().includes(texto))
      })
      montar()
      await userEvent.type(campo(), 'alfa{Enter}pintura{Enter}')
      expect(await screen.findByRole('button', { name: 'Agregar Pintura blanca' })).toBeInTheDocument()
      // Cuando llega la de «alfa», sin coincidencias, queda como código sin encontrar.
      await act(async () => { soltarAlfa([]) })
      expect(await screen.findByText(/no encontramos ese código: alfa/i)).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Agregar Pintura blanca' })).toBeInTheDocument()
    })

    it('dos nombres con coincidencias se muestran los dos, aunque el primero llegue tarde', async () => {
      let soltarAlfa
      productosPorTexto.mockImplementation(async (texto) => {
        if (texto === 'alfa') return new Promise((resolver) => { soltarAlfa = resolver })
        return [PINTURA]
      })
      montar()
      await userEvent.type(campo(), 'alfa{Enter}pintura{Enter}')
      await screen.findByRole('button', { name: 'Agregar Pintura blanca' })
      await act(async () => { soltarAlfa([TORNILLO]) })
      expect(await screen.findByRole('button', { name: 'Agregar Tornillo M6' })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Agregar Pintura blanca' })).toBeInTheDocument()
    })

    it('descartar los resultados con una búsqueda del mismo nombre en vuelo: el resultado tardío no reaparece', async () => {
      montar()
      await userEvent.type(campo(), 'pintura{Enter}')
      await screen.findByRole('button', { name: 'Agregar Pintura blanca' })
      let soltar
      proximaBusqueda(() => new Promise((resolver) => { soltar = resolver }))
      await userEvent.type(campo(), 'pintura{Enter}')
      await userEvent.click(screen.getByRole('button', { name: /descartar los resultados de pintura/i }))
      await act(async () => { soltar([PINTURA]) })
      expect(screen.queryByRole('button', { name: 'Agregar Pintura blanca' })).not.toBeInTheDocument()
    })

    it('un resultado atrasado nunca pisa a uno más nuevo del mismo nombre', async () => {
      let soltarViejo
      proximaBusqueda(() => new Promise((resolver) => { soltarViejo = resolver }))
      proximaBusqueda(async () => [PINTURA])
      montar()
      await userEvent.type(campo(), 'pintura{Enter}pintura{Enter}')
      await screen.findByRole('button', { name: 'Agregar Pintura blanca' })
      await act(async () => { soltarViejo([TORNILLO]) })
      expect(screen.queryByRole('button', { name: 'Agregar Tornillo M6' })).not.toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Agregar Pintura blanca' })).toBeInTheDocument()
    })

    it('mientras la búsqueda por nombre sigue en vuelo cuenta como pendiente: no se cobra con ella a medias', async () => {
      const alCambiarPendientes = vi.fn()
      let soltar
      proximaBusqueda(() => new Promise((resolver) => { soltar = resolver }))
      render(<BuscadorProducto alAgregar={alAgregar} alCambiarPendientes={alCambiarPendientes} />)
      await userEvent.type(campo(), 'pintura{Enter}')
      await waitFor(() => expect(productoPorCodigo).toHaveBeenCalled())
      await act(async () => {})
      expect(alCambiarPendientes).toHaveBeenLastCalledWith(1)
      await act(async () => { soltar([PINTURA]) })
      await waitFor(() => expect(alCambiarPendientes).toHaveBeenLastCalledWith(0))
    })

    it('el aviso de resultados vive en una región de estado que siempre está en la página, vacía si no hay nada', async () => {
      montar()
      const region = screen.getByRole('status', { name: /búsqueda por nombre/i })
      expect(region).toBeEmptyDOMElement()
      await userEvent.type(campo(), 'pintura{Enter}')
      await screen.findByRole('button', { name: 'Agregar Pintura blanca' })
      expect(screen.getByRole('status', { name: /búsqueda por nombre/i })).toHaveTextContent('No es un código; estos productos coinciden con "pintura".')
    })

    it('que lleguen resultados no le quita el foco al buscador', async () => {
      montar()
      await userEvent.type(campo(), 'pintura{Enter}')
      await screen.findByRole('button', { name: 'Agregar Pintura blanca' })
      expect(campo()).toHaveFocus()
    })

    it('el botón «Buscar por nombre» de un código sin encontrar sigue funcionando a mano', async () => {
      proximaBusqueda(() => Promise.reject(new Error('Se cayó')))
      montar()
      await userEvent.type(campo(), 'pintura{Enter}')
      await userEvent.click(await screen.findByRole('button', { name: /buscar por nombre el código pintura/i }))
      expect(conTexto()).toHaveLength(2)
      await userEvent.click(await screen.findByRole('button', { name: 'Agregar Pintura blanca' }))
      expect(alAgregar).toHaveBeenCalledWith(PINTURA)
      expect(screen.queryByText(/no encontramos ese código/i)).not.toBeInTheDocument()
      expect(screen.queryByText(/no es un código/i)).not.toBeInTheDocument()
      expect(campo()).toHaveFocus()
    })

    it('un nombre lento no frena los escaneos que vienen detrás', async () => {
      proximaBusqueda(() => new Promise(() => {}))
      montar()
      await userEvent.type(campo(), 'pintura{Enter}7701234567890{Enter}')
      await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO))
    })
  })

  it('un producto no vendible muestra el mensaje del servidor y no se agrega', async () => {
    montar()
    await userEvent.type(campo(), `${SIN_PRECIO.codigoBarras}{Enter}`)
    expect(await screen.findByText('Este producto no tiene precio de venta.')).toBeInTheDocument()
    expect(alAgregar).not.toHaveBeenCalled()
  })

  it('un fallo del servidor se anuncia', async () => {
    productoPorCodigo.mockRejectedValue(new Error('Se cayó'))
    montar()
    await userEvent.type(campo(), '1{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent('Se cayó')
  })

  it('la cámara no se ofrece si el navegador no sabe leer códigos', () => {
    montar()
    expect(screen.queryByRole('button', { name: /escanear con la cámara/i })).not.toBeInTheDocument()
  })

  describe('con cámara', () => {
    const parar = vi.fn()
    beforeEach(() => {
      parar.mockClear()
      Object.defineProperty(navigator, 'mediaDevices', {
        configurable: true,
        value: { getUserMedia: vi.fn(async () => ({ getTracks: () => [{ stop: parar }] })) },
      })
    })

    it('se ofrece, abre un diálogo que se cierra con Escape y apaga la cámara', async () => {
      window.BarcodeDetector = class { detect = vi.fn(async () => []) }
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      const dialogo = await screen.findByRole('dialog', { name: /escanear con la cámara/i })
      expect(dialogo).toBeInTheDocument()
      await userEvent.keyboard('{Escape}')
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      await waitFor(() => expect(parar).toHaveBeenCalled())
    })

    it('un código leído por la cámara se busca como si se hubiera escrito', async () => {
      window.BarcodeDetector = class { detect = vi.fn(async () => [{ rawValue: '7701234567890' }]) }
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO), { timeout: 3000 })
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    })

    it('pide al navegador leer también códigos QR, además de los de barras (RF-18)', async () => {
      const pedidos = []
      window.BarcodeDetector = class {
        constructor(opciones) { pedidos.push(opciones.formats) }
        detect = vi.fn(async () => [])
      }
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      await waitFor(() => expect(pedidos).toHaveLength(1))
      expect(pedidos[0]).toEqual(expect.arrayContaining(['qr_code', 'ean_13', 'code_128']))
      expect(screen.getByText(/apunta al código de barras o qr/i)).toBeInTheDocument()
    })

    it('un QR con espacios o salto de línea al final se busca limpio', async () => {
      window.BarcodeDetector = class { detect = vi.fn(async () => [{ rawValue: '  7701234567890\n' }]) }
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO), { timeout: 3000 })
    })

    it('un QR en blanco no se busca y la cámara sigue mirando', async () => {
      const detect = vi.fn(async () => [{ rawValue: '   ' }])
      window.BarcodeDetector = class { detect = detect }
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      await waitFor(() => expect(detect.mock.calls.length).toBeGreaterThan(1), { timeout: 3000 })
      expect(productoPorCodigo).not.toHaveBeenCalled()
      expect(alAgregar).not.toHaveBeenCalled()
      expect(screen.getByRole('dialog', { name: /escanear con la cámara/i })).toBeInTheDocument()
    })

    it('si el navegador no lee QR, la cámara sigue leyendo los códigos de barras', async () => {
      const pedidos = []
      window.BarcodeDetector = class {
        static getSupportedFormats = vi.fn(async () => ['ean_13', 'code_128'])
        constructor(opciones) {
          if (opciones.formats.some((f) => !['ean_13', 'code_128'].includes(f))) throw new TypeError('formato')
          pedidos.push(opciones.formats)
        }
        detect = vi.fn(async () => [{ rawValue: '7701234567890' }])
      }
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO), { timeout: 3000 })
      expect(pedidos).toEqual([['ean_13', 'code_128']])
    })

    it('si el navegador no lee ninguno de los formatos lo dice, sin abrir la cámara', async () => {
      window.BarcodeDetector = class {
        static getSupportedFormats = vi.fn(async () => ['aztec'])
        detect = vi.fn(async () => [])
      }
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      expect(await screen.findByText(/este navegador no sabe leer códigos con la cámara/i)).toBeInTheDocument()
      expect(navigator.mediaDevices.getUserMedia).not.toHaveBeenCalled()
    })

    it('si no se puede abrir la cámara lo dice y deja cerrar', async () => {
      window.BarcodeDetector = class { detect = vi.fn(async () => []) }
      navigator.mediaDevices.getUserMedia.mockRejectedValue(new Error('negado'))
      montar()
      await userEvent.click(screen.getByRole('button', { name: /escanear con la cámara/i }))
      expect(await screen.findByText(/no pudimos abrir la cámara/i)).toBeInTheDocument()
      await act(async () => {})
      await userEvent.click(screen.getByRole('button', { name: /cerrar/i }))
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    })
  })
})

describe('buscador de la caja: coincidencias mientras se escribe y cuadrícula inicial', () => {
  beforeEach(() => prepararApi())
  const llamadasCon = (texto) => productosPorTexto.mock.calls.filter((c) => c[0] === texto).length

  it('con una sola letra no busca; desde 2 caracteres busca tras 250 ms y muestra las coincidencias', async () => {
    montarConCuadricula()
    await screen.findByRole('list', { name: /para empezar a vender/i })
    productosPorTexto.mockClear()
    await userEvent.type(campo(), 'p')
    await new Promise((r) => setTimeout(r, 300))
    expect(productosPorTexto).not.toHaveBeenCalled()
    await userEvent.type(campo(), 'in')
    expect(productosPorTexto).not.toHaveBeenCalled() // todavía en espera
    const lista = await screen.findByRole('list', { name: /coincidencias con lo escrito/i })
    expect(productosPorTexto).toHaveBeenCalledTimes(1)
    expect(productosPorTexto).toHaveBeenCalledWith('pin')
    expect(within(lista).getByRole('button', { name: 'Agregar Pintura blanca' })).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: /para empezar a vender/i })).not.toBeInTheDocument()
  })

  it('escribir deprisa solo consulta el texto final (espera de 250 ms)', async () => {
    montarConCuadricula()
    await screen.findByRole('list', { name: /para empezar a vender/i })
    productosPorTexto.mockClear()
    await userEvent.type(campo(), 'pintura')
    await screen.findByRole('list', { name: /coincidencias con lo escrito/i })
    expect(productosPorTexto.mock.calls.map((c) => c[0])).toEqual(['pintura'])
  })

  it('una respuesta vieja no pisa a la más nueva', async () => {
    let soltarVieja
    productosPorTexto.mockImplementation((texto) => (texto === 'pi'
      ? new Promise((resolver) => { soltarVieja = () => resolver([PINTURA]) })
      : Promise.resolve(texto === 'tor' ? [TORNILLO] : [])))
    montar()
    await userEvent.type(campo(), 'pi')
    await waitFor(() => expect(llamadasCon('pi')).toBe(1))
    await userEvent.clear(campo())
    await userEvent.type(campo(), 'tor')
    expect(await screen.findByRole('button', { name: 'Agregar Tornillo M6' })).toBeInTheDocument()
    soltarVieja()
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.queryByRole('button', { name: 'Agregar Pintura blanca' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Agregar Tornillo M6' })).toBeInTheDocument()
  })

  it('un clic en una coincidencia la agrega, vacía el campo y devuelve el foco', async () => {
    montar()
    await userEvent.type(campo(), 'pintura')
    await userEvent.click(await screen.findByRole('button', { name: 'Agregar Pintura blanca' }))
    expect(alAgregar).toHaveBeenCalledWith(PINTURA)
    expect(campo()).toHaveValue('')
    expect(campo()).toHaveFocus()
  })

  it('Enter sigue igual: encola el código y vacía el campo sin esperar a la búsqueda', async () => {
    montar()
    await userEvent.type(campo(), '7701234567890{Enter}')
    expect(campo()).toHaveValue('')
    await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO))
    expect(llamadasCon('7701234567890')).toBe(0)
  })

  it('lo no vendible se ve con su motivo y no se puede agregar', async () => {
    montar()
    await userEvent.type(campo(), 'sin precio')
    const boton = await screen.findByRole('button', { name: `Agregar ${SIN_PRECIO.nombre}` })
    expect(boton).toBeDisabled()
    expect(screen.getAllByText(SIN_PRECIO.motivoNoVendible).length).toBeGreaterThan(0)
  })

  it('el estado de la búsqueda se anuncia en una región discreta', async () => {
    montar()
    await userEvent.type(campo(), 'pintura')
    await screen.findByRole('list', { name: /coincidencias con lo escrito/i })
    expect(screen.getByRole('status', { name: /estado de la búsqueda/i })).toHaveTextContent(/1 coincidencia/i)
    await userEvent.clear(campo())
    await userEvent.type(campo(), 'zzz')
    await waitFor(() => expect(screen.getByRole('status', { name: /estado de la búsqueda/i })).toHaveTextContent(/no hay productos/i))
  })

  it('con el campo vacío pide productosPorTexto("") y muestra hasta 12 tarjetas con nombre, código y precio', async () => {
    const muchos = Array.from({ length: 15 }, (_, i) => ({ ...TORNILLO, id: 100 + i, nombre: `Producto ${i}`, codigo: `C-${i}`, precio: 1000 }))
    productosPorTexto.mockImplementation(async (texto) => (texto === '' ? muchos : []))
    montarConCuadricula()
    const lista = await screen.findByRole('list', { name: /para empezar a vender/i })
    expect(productosPorTexto).toHaveBeenCalledWith('')
    expect(within(lista).getAllByRole('button')).toHaveLength(12)
    const primera = within(lista).getByRole('button', { name: /^Agregar Producto 0 / })
    expect(primera).toHaveTextContent('C-0')
    expect(primera).toHaveTextContent(/1\.000/)
    await userEvent.click(primera)
    expect(alAgregar).toHaveBeenCalledWith(muchos[0])
  })

  it('si la cuadrícula falla no rompe: el buscador sigue funcionando', async () => {
    productosPorTexto.mockImplementation(async (texto) => { if (texto === '') throw new Error('x'); return [] })
    montarConCuadricula()
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.queryByRole('list', { name: /para empezar a vender/i })).not.toBeInTheDocument()
    await userEvent.type(campo(), '7701234567890{Enter}')
    await waitFor(() => expect(alAgregar).toHaveBeenCalledWith(TORNILLO))
  })

  it('sin «conCuadricula» (cotizaciones) no se pide ni se muestra la cuadrícula, pero la búsqueda en vivo sí funciona', async () => {
    montar()
    await new Promise((r) => setTimeout(r, 30))
    expect(productosPorTexto).not.toHaveBeenCalled()
    expect(screen.queryByRole('list', { name: /para empezar a vender/i })).not.toBeInTheDocument()
    await userEvent.type(campo(), 'pintura')
    expect(await screen.findByRole('list', { name: /coincidencias con lo escrito/i })).toBeInTheDocument()
  })

  it('montado en StrictMode (doble efecto de desarrollo) la cuadrícula se muestra', async () => {
    render(<StrictMode><BuscadorProducto alAgregar={alAgregar} conCuadricula /></StrictMode>)
    expect(await screen.findByRole('list', { name: /para empezar a vender/i })).toBeInTheDocument()
  })

  it('escribir una letra con la cuadrícula en vuelo no la descarta', async () => {
    let soltar
    productosPorTexto.mockImplementation((texto) => (texto === ''
      ? new Promise((resolver) => { soltar = () => resolver([PINTURA]) })
      : Promise.resolve([])))
    montarConCuadricula()
    await waitFor(() => expect(soltar).toBeDefined())
    await userEvent.type(campo(), 'p')
    await act(async () => { soltar() })
    await userEvent.clear(campo())
    expect(await screen.findByRole('button', { name: /^Agregar Pintura blanca / })).toBeInTheDocument()
    expect(productosPorTexto.mock.calls.filter((c) => c[0] === '')).toHaveLength(1)
  })

  describe('vigencia de la cuadrícula (temporizadores falsos)', () => {
    const vacias = () => productosPorTexto.mock.calls.filter((c) => c[0] === '').length
    // Con temporizadores falsos userEvent se queda esperando (su envoltorio usa setTimeout): se escribe con eventos directos.
    const escanear = async (codigo) => {
      fireEvent.change(campo(), { target: { value: codigo } })
      fireEvent.submit(campo().closest('form'))
      await act(async () => { await vi.advanceTimersByTimeAsync(0) })
    }
    beforeEach(() => vi.useFakeTimers({ shouldAdvanceTime: false }))
    afterEach(() => vi.useRealTimers())
    const asentar = () => act(async () => { await vi.advanceTimersByTimeAsync(0) })

    it('dos escaneos en menos de 20 s piden la cuadrícula una sola vez; pasados 20 s se vuelve a pedir', async () => {
      montarConCuadricula()
      await asentar()
      expect(vacias()).toBe(1)
      await escanear('7701234567890')
      await escanear('7709990001112')
      expect(vacias()).toBe(1)
      await act(async () => { await vi.advanceTimersByTimeAsync(20_500) })
      await escanear('7701234567890')
      expect(vacias()).toBe(2)
    })

    it('si el servidor falla, tampoco se repite en cada escaneo: la marca de tiempo se conserva', async () => {
      productosPorTexto.mockImplementation(async (texto) => { if (texto === '') throw new Error('x'); return [] })
      montarConCuadricula()
      await asentar()
      await escanear('7701234567890')
      await escanear('7709990001112')
      expect(vacias()).toBe(1)
      await act(async () => { await vi.advanceTimersByTimeAsync(20_500) })
      await escanear('7701234567890')
      expect(vacias()).toBe(2)
    })
  })

  it('mientras haya resultados de Enter, las coincidencias en vivo no repiten los botones «Agregar»', async () => {
    montar()
    await userEvent.type(campo(), 'pintura{Enter}')
    await screen.findByRole('button', { name: 'Agregar Pintura blanca' })
    await userEvent.type(campo(), 'pintura')
    await new Promise((r) => setTimeout(r, 350))
    expect(screen.getAllByRole('button', { name: 'Agregar Pintura blanca' })).toHaveLength(1)
    expect(screen.queryByRole('list', { name: /coincidencias con lo escrito/i })).not.toBeInTheDocument()
  })

  describe('tarjetas de la cuadrícula', () => {
    // WCAG 2.5.3: el nombre lleva lo que se ve, en su orden; delante, lo que hace el botón.
    it('el nombre accesible dice que agrega y, tal como se leen, el producto, su código y su precio o su motivo', async () => {
      montarConCuadricula()
      const lista = await screen.findByRole('list', { name: /para empezar a vender/i })
      const buena = within(lista).getByRole('button', { name: /^Agregar Pintura blanca / })
      expect(buena).toHaveAccessibleName(`Agregar Pintura blanca ${PINTURA.codigo} ${PESOS.format(20000)}`)
      const mala = within(lista).getByRole('button', { name: new RegExp(`^Agregar ${SIN_PRECIO.nombre} `) })
      expect(mala).toHaveAccessibleName(`Agregar ${SIN_PRECIO.nombre} ${SIN_PRECIO.codigo} ${SIN_PRECIO.motivoNoVendible}`)
      // Ya está en el nombre: una descripción lo leería dos veces.
      expect(buena).not.toHaveAccessibleDescription()
    })

    it('una tarjeta no vendible usa aria-disabled (sigue en el orden del teclado) y no agrega nada', async () => {
      montarConCuadricula()
      const lista = await screen.findByRole('list', { name: /para empezar a vender/i })
      const mala = within(lista).getByRole('button', { name: new RegExp(`^Agregar ${SIN_PRECIO.nombre} `) })
      expect(mala).toHaveAttribute('aria-disabled', 'true')
      expect(mala).not.toBeDisabled()
      await userEvent.click(mala)
      expect(alAgregar).not.toHaveBeenCalled()
    })
  })
})
