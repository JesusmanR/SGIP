import { render, screen } from '@testing-library/react'
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

import { pesos } from './ayuda.js'
import ReciboImprimible from './ReciboImprimible.jsx'
import { armarRecibo, empresaDelRecibo } from './venta.js'

const RECIBO = {
  empresa: {
    nombre: 'Black Steel Parts', tipoDocumento: 'NIT', nit: '900123456',
    direccion: 'Carrera 5 # 10-20', telefono: '6025551234',
  },
  consecutivo: 'V-0042',
  fecha: '2026-11-16T10:30:00-05:00',
  cajero: 'Marta Ruiz',
  cliente: { nombre: 'Ana Pérez', identificacion: '1020304050' },
  lineas: [
    {
      nombre: 'Tornillo M6', cantidad: 2, precioUnitario: 10000, subtotal: 20000, descuento: 2000,
      iva: 3420, total: 21420, encargo: false, entregaEstimada: null,
    },
    {
      nombre: 'Llave de paso', cantidad: 1, precioUnitario: 15000, subtotal: 15000, descuento: 0,
      iva: 0, total: 15000, encargo: true, entregaEstimada: '2026-12-01',
    },
  ],
  subtotal: 35000, descuento: 2000, iva: 3420, total: 36420, cambio: 3580,
  pagos: [{ medio: 'Efectivo', monto: 36420, recibido: 40000, referencia: null }],
  domicilio: { direccion: 'Calle 1 # 2-3', ciudad: 'Cali', telefono: '3001112233', recibe: 'Ana', contraEntrega: false },
  porCobrar: false,
}

describe('recibo', () => {
  it('reciboImprimibleTieneLasMarcas: empresa, consecutivo, fecha, líneas, descuento, IVA, total, pagos y cambio', () => {
    const { container } = render(<ReciboImprimible recibo={RECIBO} />)
    expect(container.querySelector('.recibo')).toBeInTheDocument()
    expect(screen.getByText('Black Steel Parts')).toBeInTheDocument()
    expect(screen.getByText('NIT 900123456')).toBeInTheDocument()
    expect(screen.getByText(/V-0042/)).toBeInTheDocument()
    expect(screen.getByText(/16 nov 2026/)).toBeInTheDocument()
    expect(screen.getByText(/Marta Ruiz/)).toBeInTheDocument()
    expect(screen.getByText(/Ana Pérez/)).toBeInTheDocument()
    expect(screen.getByText('Tornillo M6')).toBeInTheDocument()
    expect(screen.getByText(/descuento/i, { selector: '.recibo-descuento' })).toHaveTextContent(pesos(2000))
    expect(screen.getByText(/^IVA/)).toHaveTextContent(pesos(3420))
    expect(screen.getByText(/^Total/)).toHaveTextContent(pesos(36420))
    expect(screen.getByText(/Efectivo/)).toHaveTextContent(pesos(36420))
    expect(screen.getByText(/^Cambio/)).toHaveTextContent(pesos(3580))
  })

  it('con impuesto al consumo: cada línea dice su impuesto («· IVA» o «· INC») y los totales separan las dos filas', () => {
    const recibo = {
      ...RECIBO,
      lineas: [
        { ...RECIBO.lineas[0], nombre: 'Tornillo M6', cantidad: 1, subtotal: 10000, descuento: 1000, iva: 1710, total: 10710, claseImpuesto: 'IVA' },
        { ...RECIBO.lineas[0], nombre: 'Gaseosa 400 ml', cantidad: 1, subtotal: 10000, descuento: 1000, iva: 720, total: 9720, claseImpuesto: 'INC' },
      ],
      subtotal: 20000, descuento: 2000, iva: 1710, inc: 720, total: 20430, cambio: 0,
      pagos: [{ medio: 'Efectivo', monto: 20430, recibido: 20430, referencia: null }],
    }
    const { container } = render(<ReciboImprimible recibo={recibo} />)
    const detalles = [...container.querySelectorAll('.recibo-linea-detalle')].map((p) => p.textContent.replaceAll(String.fromCharCode(160), ' '))
    expect(detalles[0]).toContain(`· IVA ${pesos(1710)}`)
    expect(detalles[1]).toContain(`· INC ${pesos(720)}`)
    expect(detalles[1]).not.toContain('IVA')
    expect(screen.getByText(/^IVA/, { selector: '.recibo-fila' })).toHaveTextContent(pesos(1710))
    expect(screen.getByText(/^Impuesto al consumo/, { selector: '.recibo-fila' })).toHaveTextContent(pesos(720))
  })

  it('sin impuesto al consumo no hay fila de INC; una línea INC sin impuesto no dice «· INC $0»', () => {
    const recibo = {
      ...RECIBO,
      lineas: [...RECIBO.lineas, { ...RECIBO.lineas[1], nombre: 'Gaseosa 400 ml', encargo: false, iva: 0, claseImpuesto: 'INC' }],
      inc: 0,
    }
    const { container } = render(<ReciboImprimible recibo={recibo} />)
    expect(container).not.toHaveTextContent(/impuesto al consumo/i)
    expect(container).not.toHaveTextContent(/INC/)
  })

  it('con solo impuesto al consumo (IVA en 0) no muestra la fila «IVA»', () => {
    const recibo = {
      ...RECIBO,
      lineas: [{ ...RECIBO.lineas[0], nombre: 'Gaseosa 400 ml', iva: 720, claseImpuesto: 'INC' }],
      iva: 0, inc: 720,
    }
    const { container } = render(<ReciboImprimible recibo={recibo} />)
    const filas = [...container.querySelectorAll('.recibo-totales .recibo-fila')].map((f) => f.firstChild.textContent)
    expect(filas).not.toContain('IVA')
    expect(filas).toContain('Impuesto al consumo')
  })

  it('sin ningún impuesto la fila «IVA» sale en cero, como siempre', () => {
    const recibo = { ...RECIBO, lineas: [{ ...RECIBO.lineas[1], encargo: false }], iva: 0, inc: 0 }
    render(<ReciboImprimible recibo={recibo} />)
    expect(screen.getByText(/^IVA/, { selector: '.recibo-fila' })).toHaveTextContent(pesos(0))
  })

  it('con logo lo pinta antes del nombre, con alt vacío; sin logo no hay nodo', () => {
    const { container, rerender } = render(<ReciboImprimible recibo={RECIBO} logo="blob:x" />)
    const img = container.querySelector('.recibo-logo')
    expect(img).toHaveAttribute('src', 'blob:x')
    expect(img).toHaveAttribute('alt', '')
    const nombre = container.querySelector('.recibo-empresa')
    expect(img.compareDocumentPosition(nombre) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    rerender(<ReciboImprimible recibo={RECIBO} logo={null} />)
    expect(container.querySelector('.recibo-logo')).toBeNull()
  })

  it('lleva las marcas de encargo y domicilio', () => {
    render(<ReciboImprimible recibo={RECIBO} />)
    expect(screen.getByText(/encargo — entrega estimada: 1 dic 2026/i)).toBeInTheDocument()
    expect(screen.getByText(/domicilio/i, { selector: '.recibo-marca' })).toHaveTextContent('Calle 1 # 2-3')
  })

  it('una venta por cobrar en la entrega lo dice y no muestra pagos ni cambio', () => {
    render(<ReciboImprimible recibo={{ ...RECIBO, pagos: [], cambio: 0, porCobrar: true, domicilio: { ...RECIBO.domicilio, contraEntrega: true } }} />)
    expect(screen.getByText(/por cobrar en la entrega/i)).toBeInTheDocument()
    expect(screen.queryByText(/^Cambio/)).not.toBeInTheDocument()
  })

  it('no lleva costo ni utilidad', () => {
    render(<ReciboImprimible recibo={RECIBO} />)
    expect(document.body).not.toHaveTextContent(/costo|utilidad|margen/i)
  })
})

describe('hoja de estilos de la caja', () => {
  const css = readFileSync('src/estilos/caja.css', 'utf8')

  it('imprime en tirilla de 80 mm y solo el recibo', () => {
    expect(css).not.toMatch(/size:\s*80mm\s+auto/)
    expect(css).toMatch(/@media print/)
    expect(css).toMatch(/display:\s*none/)
  })

  it('el logo se encaja en 50 × 20 mm conservando la proporción, sobre papel blanco', () => {
    const regla = css.match(/\.recibo-logo\s*\{([^}]*)\}/)
    expect(regla, 'falta la regla .recibo-logo').not.toBeNull()
    expect(regla[1]).toMatch(/width:\s*50mm/)
    expect(regla[1]).toMatch(/height:\s*20mm/)
    expect(regla[1]).toMatch(/object-fit:\s*contain/)
    expect(regla[1]).toMatch(/background:\s*var\(--tarjeta\)/)
  })

  it('el mensaje de por qué no se puede cobrar conserva su color de aviso y su peso', () => {
    const regla = css.match(/\.caja-total-mensaje\s*\{([^}]*)\}/)
    expect(regla, 'falta la regla .caja-total-mensaje').not.toBeNull()
    expect(regla[1]).toMatch(/color:\s*var\(--aviso\)/)
    expect(regla[1]).toMatch(/font-weight:\s*(600|700)/)
  })

  it('el resumen fijo no deja «Cobrar» fuera de alcance en una pantalla baja', () => {
    const regla = css.match(/\.caja-columna-resumen\s*\{([^}]*)\}/)
    expect(regla[1]).toMatch(/max-height:\s*calc\(100vh/)
    expect(regla[1]).toMatch(/overflow-y:\s*auto/)
  })

  // Muchas cajas son portátiles de 1280-1366 px: con una sola columna «Cobrar» quedaba unos 1500 px
  // por debajo del carrito. Las dos columnas se mantienen desde 1024 px (ruling del orquestador).
  it('las dos columnas pasan a una sola solo por debajo de 64 rem (1024 px)', () => {
    expect(css).toMatch(/@media \(max-width: 63\.99rem\)\s*\{\s*\.caja-rejilla\s*\{\s*grid-template-columns:\s*minmax\(0,\s*1fr\);/)
    expect(css).not.toMatch(/@media \(max-width: 85rem\)/)
  })

  it('por debajo de 90 rem el resumen se estrecha a 18 rem para dejar sitio al carrito', () => {
    expect(css).toMatch(/@media \(max-width: 89\.99rem\)\s*\{\s*\.caja-rejilla\s*\{\s*grid-template-columns:\s*minmax\(0,\s*1fr\)\s+18rem/)
  })

  it('un total largo (9 cifras) baja bajo su rótulo en lugar de desbordar el resumen angosto', () => {
    expect(css.match(/\.caja-total\s*\{([^}]*)\}/)[1]).toMatch(/flex-wrap:\s*wrap/)
  })

  // Entre 1024 y ~1300 px la columna de las tarjetas mide menos que la tabla del carrito (~650 px):
  // la tabla pasa a filas apiladas según el ancho de su tarjeta, no el de la ventana, y «Quitar» queda a la vista.
  it('las tablas de las tarjetas de la rejilla se apilan cuando su tarjeta es angosta (consulta de contenedor)', () => {
    expect(css.match(/\.caja-rejilla \.tarjeta-seccion\s*\{([^}]*)\}/)[1]).toMatch(/container:\s*seccion-caja \/ inline-size/)
    const consulta = /@container seccion-caja \(max-width: 41rem\)\s*\{([\s\S]*?)\n\}/.exec(css)
    expect(consulta, 'falta la consulta de contenedor').not.toBeNull()
    expect(consulta[1]).toMatch(/\.tabla-tarjetas thead\s*\{\s*display:\s*none/)
    expect(consulta[1]).toMatch(/\[data-etiqueta\]::before\s*\{[^}]*content:\s*attr\(data-etiqueta\)/)
  })

  // Ronda 2: con el carrito apilado cada producto gastaba ~280 px (un rótulo y un valor por renglón).
  // En una tarjeta angosta cada línea va en dos filas: nombre | total | quitar y cantidad | precio | descuento.
  it('el carrito angosto acomoda cada línea en dos filas por áreas de rejilla', () => {
    const consulta = /@container seccion-caja \(max-width: 41rem\)\s*\{([\s\S]*?)\n\}/.exec(css)[1]
    const fila = consulta.match(/\.caja-carrito \.tabla-tarjetas tr\s*\{([^}]*)\}/)?.[1]
    expect(fila, 'falta la fila compacta del carrito').toBeDefined()
    expect(fila).toMatch(/display:\s*grid/)
    expect(fila).toMatch(/grid-template-areas:\s*"producto producto total quitar"\s*"cantidad precio descuento descuento"/)
    for (const area of ['producto', 'cantidad', 'precio', 'descuento', 'total', 'quitar']) {
      expect(consulta).toMatch(new RegExp(String.raw`\.caja-linea-${area}\s*\{[^}]*grid-area:\s*${area}`))
    }
    // El rótulo va encima del dato, en pequeño; el nombre y «Quitar» no lo repiten.
    expect(consulta).toMatch(/\.caja-carrito \.tabla-tarjetas :is\(\.caja-linea-producto, \.caja-linea-quitar\)::before\s*\{\s*content:\s*none/)
    // Una cifra solo se parte por el espacio tras «$», no a mitad de número (lo hacía a 390 px).
    expect(consulta).toMatch(/:is\(\.caja-linea-precio, \.caja-linea-total\)\s*\{[^}]*overflow-wrap:\s*break-word/)
  })

  it('en el celular (tarjeta de menos de 24 rem) el carrito compacto aprieta huecos y cantidad para que quepa el precio', () => {
    const angosta = /@container seccion-caja \(max-width: 24rem\)\s*\{([\s\S]*?)\n\}/.exec(css)?.[1]
    expect(angosta, 'falta la consulta de 24rem').toBeDefined()
    expect(angosta).toMatch(/\.caja-carrito \.tabla-tarjetas tr\s*\{[^}]*column-gap:\s*var\(--espacio-1\)/)
    expect(angosta).toMatch(/\.caja-carrito \.tabla-tarjetas \.caja-cantidad\s*\{[^}]*width:\s*3\.5rem/)
  })

  // «Turno cerrado» y «Devolución registrada» son TarjetaSeccion sin descripción con sus hijos en
  // rejilla: el margen de la cabecera se sumaba al hueco de la rejilla (y al relleno del desglose) y
  // dejaba 28-40 px vacíos bajo el título.
  it('sin descripción no queda hueco bajo el título de una tarjeta de cierre', () => {
    expect(css.match(/\.caja-cerrado > \.tarjeta-seccion-cabeza\s*\{([^}]*)\}/)?.[1]).toMatch(/margin-bottom:\s*var\(--espacio-1\)/)
    expect(css.match(/\.caja-cerrado \.caja-desglose\s*\{([^}]*)\}/)?.[1]).toMatch(/padding-top:\s*0/)
  })

  it('la columna de las tarjetas encoge con la rejilla: si la tabla no cabe, se desplaza dentro de su caja y no pasa bajo el resumen', () => {
    const regla = css.match(/\.caja-secciones\s*\{([^}]*)\}/)
    expect(regla[1]).toMatch(/grid-template-columns:\s*minmax\(0,\s*1fr\)/)
  })

  it('no escribe colores sueltos: todo sale de tokens.css', () => {
    const sinComentarios = css.replace(/\/\*[\s\S]*?\*\//g, '')
    expect(sinComentarios).not.toMatch(/#[0-9a-fA-F]{3,8}\b/)
    expect(sinComentarios).not.toMatch(/\b(rgb|rgba|hsl|hsla|oklch)\(/)
  })

  it('reciboMuestraDireccionYTelefono: la dirección y el teléfono de la empresa, y CC si es cédula', () => {
    const { rerender } = render(<ReciboImprimible recibo={RECIBO} />)
    const cabecera = document.querySelector('.recibo-cabecera')
    expect(cabecera).toHaveTextContent('Carrera 5 # 10-20')
    expect(cabecera).toHaveTextContent('6025551234')
    rerender(<ReciboImprimible recibo={{ ...RECIBO, empresa: { ...RECIBO.empresa, tipoDocumento: 'CC', nit: '1020304050', direccion: null, telefono: null } }} />)
    expect(screen.getByText('CC 1020304050')).toBeInTheDocument()
    expect(document.querySelector('.recibo-cabecera').querySelectorAll('p')).toHaveLength(2)
  })

  it('reciboInmediatoYReimpresionMuestranLoMismo: la copia de la venta y la del Recibo dan el mismo papel', () => {
    const copia = { nombre: 'Black Steel Parts', tipoDocumento: 'NIT', nit: '900123456', direccion: 'Carrera 5 # 10-20', telefono: '6025551234' }
    const inmediato = armarRecibo({
      empresa: { razonSocial: 'Otro nombre hoy', nit: '1' },
      venta: { consecutivo: 'V-0042', total: 0, cambio: 0, lineas: [], empresa: copia },
      lineas: [], pagos: [], cliente: null, cajero: 'Marta Ruiz', domicilio: null,
    })
    const reimpreso = {
      ...inmediato,
      empresa: empresaDelRecibo({
        empresa: 'Black Steel Parts', tipoDocumentoEmpresa: 'NIT', nitEmpresa: '900123456',
        direccionEmpresa: 'Carrera 5 # 10-20', telefonoEmpresa: '6025551234',
      }),
    }
    expect(inmediato.empresa).toEqual(copia)
    expect(reimpreso.empresa).toEqual(copia)
    const a = render(<ReciboImprimible recibo={inmediato} />)
    const textoA = a.container.querySelector('.recibo-cabecera').textContent
    a.unmount()
    const b = render(<ReciboImprimible recibo={reimpreso} />)
    expect(b.container.querySelector('.recibo-cabecera').textContent).toBe(textoA)
  })

  it('si la venta no trae copia (reintento anterior) cae a los datos actuales de la empresa', () => {
    const r = armarRecibo({
      empresa: { razonSocial: 'Razón S.A.S.', nombreComercial: 'Comercial', tipoDocumento: 'CC', nit: '55', direccion: 'Calle 1', telefono: '300' },
      venta: { consecutivo: 'V-1', total: 0, cambio: 0, lineas: [], empresa: null },
      lineas: [], pagos: [], cliente: null, cajero: 'M', domicilio: null,
    })
    expect(r.empresa).toEqual({ nombre: 'Comercial', tipoDocumento: 'CC', nit: '55', direccion: 'Calle 1', telefono: '300' })
  })
})
