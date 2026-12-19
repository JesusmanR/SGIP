import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { MEDIOS, pesos } from './ayuda.js'
import Cobro from './Cobro.jsx'

const alCobrar = vi.fn()
beforeEach(() => vi.clearAllMocks())

const VISTA = { subtotal: 10000, descuento: 0, iva: 1900, total: 11900, motivo: null, lineas: [{}] }
const MEDIOS_CAJA = MEDIOS.filter((m) => m.tipo !== 'SALDO_A_FAVOR')

function Pantalla({
  vista = VISTA, saldo = 0, bloqueo = null, contraEntrega = false, sinConexion = false, medios = MEDIOS, cargandoMedios = false,
  ...resto
}) {
  const [pagos, setPagos] = useState([])
  return (
    <Cobro
      vista={vista} medios={medios} saldo={saldo} pagos={pagos} alCambiarPagos={setPagos}
      bloqueo={bloqueo} contraEntrega={contraEntrega} sinConexion={sinConexion} enviando={false} alCobrar={alCobrar}
      cargandoMedios={cargandoMedios} {...resto}
    />
  )
}

const cobrar = () => screen.getByRole('button', { name: /^cobrar$/i })
async function agregarPago(monto, extra = {}) {
  const campoMonto = screen.getByLabelText(/^monto$/i)
  await userEvent.clear(campoMonto)
  await userEvent.type(campoMonto, String(monto))
  if (extra.recibido) await userEvent.type(screen.getByLabelText(/^recibido$/i), String(extra.recibido))
  await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
}

describe('cobro', () => {
  it('muestra el total, el desglose y el monto sugerido', () => {
    render(<Pantalla />)
    expect(screen.getByTestId('total-a-cobrar')).toHaveTextContent(pesos(11900))
    expect(screen.getByText(/^IVA$/)).toBeInTheDocument()
    expect(screen.getByLabelText(/^monto$/i)).toHaveValue('11900')
  })

  it('con impuesto al consumo: «IVA» muestra el impuesto menos el INC y aparte va «Impuesto al consumo»', () => {
    // Caso compartido 1: iva (todo) 2 430 e inc 720.
    render(<Pantalla vista={{ subtotal: 20000, descuento: 2000, iva: 2430, inc: 720, total: 20430, motivo: null, lineas: [{}] }} />)
    const fila = (rotulo) => screen.getByText(rotulo, { selector: 'dt' }).closest('div')
    expect(fila(/^IVA$/)).toHaveTextContent(pesos(1710))
    expect(fila(/^Impuesto al consumo$/)).toHaveTextContent(pesos(720))
    expect(screen.getByTestId('total-a-cobrar')).toHaveTextContent(pesos(20430))
  })

  it('sin impuesto al consumo no hay fila de INC y el IVA es todo el impuesto', () => {
    render(<Pantalla vista={{ ...VISTA, inc: 0 }} />)
    expect(screen.queryByText(/impuesto al consumo/i)).not.toBeInTheDocument()
    expect(screen.getByText(/^IVA$/, { selector: 'dt' }).closest('div')).toHaveTextContent(pesos(1900))
  })

  it('el cobro con un clic del caso compartido 1 entrega un pago de 20 430', async () => {
    render(<Pantalla vista={{ subtotal: 20000, descuento: 2000, iva: 2430, inc: 720, total: 20430, motivo: null, lineas: [{}] }} />)
    expect(cobrar()).toBeEnabled()
    await userEvent.click(cobrar())
    expect(alCobrar).toHaveBeenCalledWith([expect.objectContaining({ monto: 20430, recibido: 20430 })])
  })

  it('cobrarDeshabilitadoHastaCuadrar: solo se habilita cuando lo pagado es igual al total', async () => {
    render(<Pantalla />)
    await userEvent.clear(screen.getByLabelText(/^monto$/i))
    await userEvent.type(screen.getByLabelText(/^monto$/i), '5000')
    expect(cobrar()).toBeDisabled()
    await agregarPago(5000)
    expect(cobrar()).toBeDisabled()
    expect(screen.getByText(/falta por pagar/i, { selector: '.caja-falta-pagar' })).toHaveTextContent(pesos(6900))
    expect(screen.getByText(/falta por pagar/i, { selector: '.caja-falta-pagar' })).toHaveAttribute('aria-live', 'polite')
    expect(screen.getByLabelText(/^monto$/i)).toHaveValue('6900')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    expect(cobrar()).toBeEnabled()
    await userEvent.click(cobrar())
    expect(alCobrar).toHaveBeenCalledTimes(1)
  })

  describe('venta con un clic', () => {
    it('sin pagos, con el monto del total y efectivo, «Cobrar» ya está habilitado y entrega ese pago', async () => {
      render(<Pantalla />)
      expect(cobrar()).toBeEnabled()
      await userEvent.click(cobrar())
      expect(alCobrar).toHaveBeenCalledTimes(1)
      expect(alCobrar.mock.calls[0][0]).toEqual([
        expect.objectContaining({ medioId: 1, tipo: 'EFECTIVO', monto: 11900, recibido: 11900 }),
      ])
      expect(screen.getByRole('list', { name: /pagos de la venta/i })).toBeInTheDocument()
    })

    it('«Recibido» menor que el monto no habilita y el aviso dice por qué', async () => {
      render(<Pantalla />)
      await userEvent.type(screen.getByLabelText(/^recibido$/i), '5000')
      expect(cobrar()).toBeDisabled()
      expect(screen.getByText(/lo recibido no alcanza/i, { selector: '.caja-total-mensaje' })).toBeInTheDocument()
    })

    it('«Recibido» mayor o igual habilita (hay cambio)', async () => {
      render(<Pantalla />)
      await userEvent.type(screen.getByLabelText(/^recibido$/i), '20000')
      expect(cobrar()).toBeEnabled()
      await userEvent.click(cobrar())
      expect(alCobrar.mock.calls[0][0][0]).toEqual(expect.objectContaining({ monto: 11900, recibido: 20000 }))
    })

    it('un monto distinto del total no habilita: se usa «Agregar pago»', async () => {
      render(<Pantalla />)
      await userEvent.clear(screen.getByLabelText(/^monto$/i))
      await userEvent.type(screen.getByLabelText(/^monto$/i), '5000')
      expect(cobrar()).toBeDisabled()
      expect(screen.getByText(/agrega el pago/i, { selector: '.caja-total-mensaje' })).toBeInTheDocument()
    })

    it('con tarjeta pide la referencia antes de habilitar', async () => {
      render(<Pantalla />)
      await userEvent.selectOptions(screen.getByLabelText(/medio de pago/i), 'Tarjeta')
      expect(cobrar()).toBeDisabled()
      expect(screen.getByText(/escribe el número de aprobación/i, { selector: '.caja-total-mensaje' })).toBeInTheDocument()
      await userEvent.type(screen.getByLabelText(/aprobación/i), 'A-77')
      expect(cobrar()).toBeEnabled()
      await userEvent.click(cobrar())
      expect(alCobrar.mock.calls[0][0]).toEqual([expect.objectContaining({ tipo: 'TARJETA', referencia: 'A-77' })])
    })

    it('con transferencia pide la referencia antes de habilitar', async () => {
      render(<Pantalla />)
      await userEvent.selectOptions(screen.getByLabelText(/medio de pago/i), 'Transferencia')
      expect(cobrar()).toBeDisabled()
      expect(screen.getByText(/escribe la referencia/i, { selector: '.caja-total-mensaje' })).toBeInTheDocument()
    })

    it('mientras cargan los medios de pago no dice que no hay medios', () => {
      render(<Pantalla medios={[]} cargandoMedios />)
      expect(cobrar()).toBeDisabled()
      expect(screen.queryByText(/no hay medios de pago activos/i)).not.toBeInTheDocument()
      expect(screen.getByText(/cargando medios de pago/i, { selector: '.caja-total-mensaje' })).toBeInTheDocument()
    })

    it('si de verdad no hay medios activos, lo dice', () => {
      render(<Pantalla medios={[]} />)
      expect(screen.getByText(/no hay medios de pago activos/i, { selector: '.caja-total-mensaje' })).toBeInTheDocument()
    })

    it('con un pago parcial agregado, «Cobrar» sigue pidiendo cuadrar los pagos', async () => {
      render(<Pantalla />)
      await agregarPago(5000)
      expect(cobrar()).toBeDisabled()
    })

    it('un bloqueo de la venta manda sobre el aviso del pago', () => {
      render(<Pantalla bloqueo="Agrega al menos un producto." />)
      expect(cobrar()).toBeDisabled()
      expect(screen.getByText('Agrega al menos un producto.', { selector: '.caja-total-mensaje' })).toBeInTheDocument()
    })
  })

  it('un pago de más no se agrega', async () => {
    render(<Pantalla />)
    await agregarPago(12000)
    expect(screen.getByRole('alert')).toHaveTextContent(/no puede pasar de lo que falta/i)
    expect(cobrar()).toBeDisabled()
  })

  it('cambioEnEfectivo: calcula las vueltas con lo recibido', async () => {
    render(<Pantalla />)
    await agregarPago(11900, { recibido: 20000 })
    expect(screen.getByText(/^cambio/i)).toHaveTextContent(pesos(8100))
    expect(cobrar()).toBeEnabled()
  })

  it('el efectivo recibido no puede ser menos que el monto', async () => {
    render(<Pantalla />)
    await agregarPago(11900, { recibido: 5000 })
    expect(screen.getByRole('alert')).toHaveTextContent(/lo recibido no alcanza/i)
  })

  it('tarjeta pide el número de aprobación y transferencia la referencia', async () => {
    render(<Pantalla />)
    await userEvent.selectOptions(screen.getByLabelText(/medio de pago/i), 'Tarjeta')
    expect(screen.getByLabelText(/n\.º de aprobación/i)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    expect(screen.getByRole('alert')).toHaveTextContent(/escribe el número de aprobación/i)
    await userEvent.type(screen.getByLabelText(/n\.º de aprobación/i), 'A123')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    expect(screen.getByRole('button', { name: /quitar pago de tarjeta/i })).toBeInTheDocument()
    expect(cobrar()).toBeEnabled()
    await userEvent.click(screen.getByRole('button', { name: /quitar pago de tarjeta/i }))
    expect(cobrar()).toBeDisabled()
    await userEvent.selectOptions(screen.getByLabelText(/medio de pago/i), 'Transferencia')
    expect(screen.getByLabelText(/^referencia$/i)).toBeInTheDocument()
  })

  it('el saldo a favor solo aparece con saldo, y no se pasa del saldo', async () => {
    const { rerender } = render(<Pantalla saldo={0} />)
    expect(within(screen.getByLabelText(/medio de pago/i)).queryByRole('option', { name: /saldo a favor/i })).toBeNull()
    rerender(<Pantalla saldo={5000} />)
    await userEvent.selectOptions(screen.getByLabelText(/medio de pago/i), 'Saldo a favor')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    expect(screen.getByRole('alert')).toHaveTextContent(/el saldo a favor disponible es/i)
    expect(screen.getByRole('alert')).toHaveTextContent(pesos(5000))
    expect(cobrar()).toBeDisabled()
  })

  it('contra entrega no lleva pagos y el botón dice lo que hace', async () => {
    render(<Pantalla contraEntrega />)
    expect(screen.queryByLabelText(/medio de pago/i)).not.toBeInTheDocument()
    const boton = screen.getByRole('button', { name: /registrar para cobrar en la entrega/i })
    expect(boton).toBeEnabled()
    await userEvent.click(boton)
    expect(alCobrar).toHaveBeenCalled()
  })

  it('un bloqueo se dice con palabras y deshabilita el botón', async () => {
    render(<Pantalla bloqueo="Una venta no puede quedar en cero." />)
    expect(screen.getByText('Una venta no puede quedar en cero.')).toBeInTheDocument()
    expect(cobrar()).toBeDisabled()
  })

  it('sin conexión no se puede cobrar aunque todo cuadre', async () => {
    render(<Pantalla sinConexion />)
    await agregarPago(11900)
    expect(cobrar()).toBeDisabled()
  })

  it('no habla de costo ni de margen', () => {
    render(<Pantalla medios={MEDIOS_CAJA} />)
    expect(document.body).not.toHaveTextContent(/costo|margen|utilidad/i)
  })
})

describe('el cliente de la venta junto a «Cobrar»', () => {
  const ANA = { id: 7, nombre: 'Ana Pérez', tipoDocumento: 'CC', identificacion: '1020304050' }
  const linea = () => screen.getByText(/^Cliente:/)

  it('sin cliente dice «Consumidor final» y «Cambiar» lleva al bloque del cliente', async () => {
    const alCambiarCliente = vi.fn()
    render(<Pantalla cliente={null} alCambiarCliente={alCambiarCliente} />)
    expect(linea()).toHaveTextContent('Cliente: Consumidor final')
    const cambiar = screen.getByRole('button', { name: 'Cambiar cliente' })
    expect(cambiar).toHaveTextContent('Cambiar')
    await userEvent.click(cambiar)
    expect(alCambiarCliente).toHaveBeenCalledTimes(1)
  })

  it('con un cliente identificado muestra su nombre y su documento', () => {
    render(<Pantalla cliente={ANA} alCambiarCliente={vi.fn()} />)
    expect(linea()).toHaveTextContent('Cliente: Ana Pérez · CC 1020304050')
  })

  it('el cliente de una cotización (sin tipo de documento) se muestra sin huecos', () => {
    render(<Pantalla cliente={{ id: 7, nombre: 'Ana Pérez', identificacion: '1020304050' }} alCambiarCliente={vi.fn()} />)
    expect(linea()).toHaveTextContent(/^Cliente: Ana Pérez · 1020304050$/)
  })

  it('la línea va en el resumen antes de «Cobrar»', () => {
    render(<Pantalla cliente={null} alCambiarCliente={vi.fn()} />)
    expect(linea().compareDocumentPosition(cobrar()) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  // En escritorio el bloque de «Cobrar» queda fijo abajo del resumen (caja.css): el cliente va con él para seguir a la vista.
  it('la línea va dentro del mismo bloque que «Cobrar»', () => {
    render(<Pantalla cliente={null} alCambiarCliente={vi.fn()} />)
    expect(linea().closest('.caja-cobrar-bloque')).toBe(cobrar().closest('.caja-cobrar-bloque'))
  })

  it('sin quien la cambie (el cobro de un domicilio) no se muestra', () => {
    render(<Pantalla />)
    expect(screen.queryByText(/^Cliente:/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cambiar cliente' })).not.toBeInTheDocument()
  })
})

describe('por qué no se puede cobrar, junto al botón', () => {
  it('el motivo va justo encima de «Cobrar», dentro del mismo bloque', () => {
    render(<Pantalla bloqueo="Falta la ciudad del domicilio." />)
    const motivo = screen.getByText('Falta la ciudad del domicilio.', { selector: '.caja-total-mensaje' })
    const boton = cobrar()
    expect(motivo.closest('.caja-cobrar-bloque')).toBe(boton.closest('.caja-cobrar-bloque'))
    expect(motivo.compareDocumentPosition(boton) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('si «Agregar pago» falló, el motivo también se ve junto a «Cobrar», no solo en el formulario', async () => {
    render(<Pantalla />)
    await userEvent.selectOptions(screen.getByLabelText(/medio de pago/i), 'Transferencia')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    expect(cobrar()).toBeDisabled()
    expect(screen.getByRole('alert')).toHaveTextContent('Escribe la referencia.')
    expect(screen.getByText('Escribe la referencia.', { selector: '.caja-total-mensaje' })).toBeInTheDocument()
  })

  it('con un pago parcial, «Falta por pagar» se dice una sola vez y junto a «Cobrar»', async () => {
    render(<Pantalla />)
    await agregarPago(5000)
    expect(cobrar()).toBeDisabled()
    const falta = screen.getByText(/falta por pagar/i)
    expect(falta).toHaveTextContent(pesos(6900))
    expect(falta.closest('.caja-cobrar-bloque')).toBe(cobrar().closest('.caja-cobrar-bloque'))
    expect(document.querySelector('.caja-total-mensaje')).not.toHaveTextContent(/\d/)
    expect(document.querySelector('.caja-total-mensaje')).toHaveTextContent('Agrega el pago que falta para cubrir el total.')
  })

  it('mientras se busca un producto escaneado, lo dice encima de «Cobrar»', () => {
    render(<Pantalla esperando />)
    expect(cobrar()).toBeDisabled()
    expect(screen.getByText('Buscando el producto escaneado…', { selector: '.caja-total-mensaje' })).toBeInTheDocument()
  })
})
