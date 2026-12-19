import { useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import Confirmacion from '../../componentes/comun/Confirmacion.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { ErrorApi, api } from '../../servicios/api.js'
import {
  abrirTurno, datosDeLaEmpresa, mediosDePago, saldoDeCliente, turnoActual,
} from '../../servicios/api/caja.js'
import { PESOS } from '../../servicios/formato.js'
import { obtenerLogo } from '../../servicios/logo.js'
import { esAdministrador, leerSesion } from '../../servicios/sesion.js'
import '../../estilos/caja.css'
import BuscadorProducto from './BuscadorProducto.jsx'
import { calcularVistaPrevia } from './calculo.js'
import CargarCotizacion from './CargarCotizacion.jsx'
import Carrito from './Carrito.jsx'
import Cobro from './Cobro.jsx'
import DatosCliente from './DatosCliente.jsx'
import DialogoPin from './DialogoPin.jsx'
import ReciboImprimible from './ReciboImprimible.jsx'
import TicketVenta from './TicketVenta.jsx'
import useEnLinea from './useEnLinea.js'
import { imprimirRecibo } from './imprimir.js'
import useVentaEnCurso, { MENSAJE_AMBIGUO } from './useVentaEnCurso.js'
import {
  agregarProducto, armarRecibo, armarSolicitud, bloqueoDeVenta, cargaDeCotizacion, descuentoDe,
  errorDeEstado, limitarCambios, lineasConPreciosDeHoy, lineasParaVista, motivosDeAutorizacion, puedeCobrar,
} from './venta.js'

// Pantalla de la caja (mostrador). `Caja` pide el turno actual: sin turno muestra `AbrirTurno`; con turno,
// `Venta`, que arma el carrito, el cliente, los pagos y registra la venta con `useVentaEnCurso`.
// Los cálculos de dinero son del servidor: aquí solo hay una vista previa (`calculo.js`).
const SIN_DESCUENTO = { tipo: 'PORCENTAJE', valor: '' }
// La base de efectivo debe ser un entero de hasta 12 cifras.
const BASE = /^\d{1,12}$/
const VENCIO_MIENTRAS_COBRABAS = /^La cotización venció mientras la cobrabas/

/** Lo que se le dice al cajero de un fallo: el texto del servidor si respondió; si no, que revise la conexión. */
function textoDeFallo(error, que) {
  if (error instanceof ErrorApi) return error.message || `No se pudo ${que}.`
  return `No se pudo ${que}. Revisa la conexión e inténtalo otra vez.`
}

/** Sin turno abierto no se vende: el cajero cuenta lo que hay en el cajón y lo abre. */
function AbrirTurno({ alAbrir }) {
  const [base, setBase] = useState('')
  const [motivo, setMotivo] = useState(null)
  const [fallo, setFallo] = useState(null)
  const [enviando, setEnviando] = useState(false)

  /** Abre el turno: valida la base de efectivo, la manda a la API y entrega el turno abierto a quien lo pidió. */
  async function enviar(evento) {
    evento.preventDefault()
    setFallo(null)
    if (!BASE.test(base.trim())) {
      setMotivo('Escribe la base de efectivo en pesos enteros; si no hay, escribe 0.')
      return
    }
    setMotivo(null)
    setEnviando(true)
    try {
      alAbrir(await abrirTurno(Number(base.trim())))
    } catch (error) {
      setFallo(error.message || 'No se pudo abrir el turno.')
      setEnviando(false)
    }
  }

  return (
    <section className="caja-abrir tarjeta" aria-label="Abrir turno">
      <h2>Abrir turno</h2>
      <p className="nota">Cuenta el efectivo que hay en el cajón. Sin un turno abierto no se puede vender.</p>
      {fallo && <Aviso tipo="peligro">{fallo}</Aviso>}
      <form onSubmit={enviar} noValidate>
        <Campo etiqueta="Base de efectivo" motivo={motivo ?? undefined}>
          <input type="text" inputMode="numeric" autoComplete="off" value={base} onChange={(e) => setBase(e.target.value)} />
        </Campo>
        <button type="submit" className="boton" disabled={enviando}>Abrir turno</button>
      </form>
    </section>
  )
}

/**
 * La venta en curso. Su estado vive aquí, en memoria. Lo único que se guarda en sessionStorage es una
 * venta que quedó sin saber si se registró (clave y cuerpo exacto, nunca el PIN): ver `useVentaEnCurso`.
 */
function Venta({ turno }) {
  // --- Estado de la venta: carrito, cliente, domicilio, cotización, descuento, pagos y diálogos ---
  const sesion = leerSesion()
  const enLinea = useEnLinea()
  const empresa = useDatos(() => datosDeLaEmpresa())
  const medios = useDatos(() => mediosDePago())
  // La clave de idempotencia, el cuerpo enviado y el resultado ambiguo viven en el hook.
  const envio = useVentaEnCurso()

  const [lineas, setLineas] = useState([])
  const [cliente, setCliente] = useState(null)
  const [domicilio, setDomicilio] = useState(null)
  // La cotización que se cobra: `{ id, numero, preciosCongelados, texto, avisos }`, o null.
  const [cotizacion, setCotizacion] = useState(null)
  const [quitandoCotizacion, setQuitandoCotizacion] = useState(false)
  const [descuentoTotal, setDescuentoTotal] = useState(SIN_DESCUENTO)
  const [motivoEncargo, setMotivoEncargo] = useState('')
  const [pagos, setPagos] = useState([])
  const pagoAgregadoSolo = useRef(null) // los pagos de antes, si «Cobrar» agregó el pago y el PIN aún no se confirma
  const [saldo, setSaldo] = useState(0)
  const [medioSaldoId, setMedioSaldoId] = useState(null)
  // Una venta restaurada tras recargar: ya no hay carrito, solo se puede reintentar su cuerpo guardado o abandonarla.
  const [registrada, setRegistrada] = useState(null)
  const [dialogo, setDialogo] = useState(null) // 'pin' | null
  const [mensaje, setMensaje] = useState(null)
  const [abandonando, setAbandonando] = useState(false)
  const [recibo, setRecibo] = useState(null)
  const [impreso, setImpreso] = useState(false)
  const [falloImpresion, setFalloImpresion] = useState(false)
  // La URL del logo para el recibo; sin ella (o mientras llega) el recibo sale sin logo.
  const [logo, setLogo] = useState(null)
  // Cada venta nueva estrena el formulario del cliente: no queda nada del anterior.
  const [epoca, setEpoca] = useState(0)
  // Cuántos escaneos siguen buscándose: mientras haya, no se cobra (podrían entrar a la venta).
  const [escaneando, setEscaneando] = useState(false)
  const buscador = useRef(null)
  // Cada carga de cotización lleva su número: cerrar el diálogo (o pedir otra) invalida la que sigue en vuelo.
  const cargaN = useRef(0)
  const tituloRecibo = useRef(null)
  const bloqueCliente = useRef(null) // «Cambiar», en el resumen, lleva aquí el foco

  // Se precarga al abrir la caja para que el recibo ya lo tenga cuando salga la venta.
  const logoUrl = empresa.datos?.logoUrl ?? null
  useEffect(() => {
    let vigente = true
    obtenerLogo(logoUrl).then((url) => { if (vigente) setLogo(url) })
    return () => { vigente = false }
  }, [logoUrl])

  // El foco vuelve al buscador al cargar, al cerrar un diálogo y al empezar otra venta.
  useEffect(() => {
    // Efectos de foco: el foco vuelve al buscador cuando no hay diálogo ni recibo.
    if (!dialogo && !recibo) buscador.current?.focus()
  }, [dialogo, recibo])

  // Tras registrar, el foco va al encabezado del recibo: así se anuncia «Venta registrada».
  useEffect(() => {
    if (recibo) tituloRecibo.current?.focus()
  }, [recibo])

  // Al cargar o quitar una cotización el botón que tenía el foco desaparece: el foco vuelve al buscador.
  const hayCotizacion = Boolean(cotizacion)
  useEffect(() => {
    buscador.current?.focus()
  }, [hayCotizacion])

  useEffect(() => {
    // Efecto: al elegir cliente se consulta su saldo a favor (para ofrecerlo como medio de pago); sin cliente, el saldo es 0.
    if (!cliente) {
      setSaldo(0)
      setMedioSaldoId(null)
      return undefined
    }
    let vigente = true
    saldoDeCliente(cliente.id)
      .then((r) => {
        if (!vigente) return
        setSaldo(Number(r?.saldo) || 0)
        setMedioSaldoId(r?.medioId ?? null)
      })
      .catch(() => { if (vigente) setSaldo(0) })
    return () => { vigente = false }
  }, [cliente])

  // --- Cálculo y reglas derivadas: vista previa de totales, bloqueos para cobrar y si hace falta el PIN de un administrador ---
  const vista = useMemo(
    () => calcularVistaPrevia(lineasParaVista(lineas), descuentoDe(descuentoTotal)),
    [lineas, descuentoTotal],
  )
  const bloqueo = bloqueoDeVenta({ lineas, vista, domicilio, motivoEncargo })
  // Sin carrito y con una venta ambigua solo puede haber una restaurada: sus motivos vienen de lo guardado.
  const restaurada = envio.restaurada && lineas.length === 0 && envio.estado === 'ambiguo'
  const motivos = restaurada ? envio.motivos : motivosDeAutorizacion(lineas, descuentoTotal)
  const necesitaPin = motivos.length > 0 && !esAdministrador(sesion)
  const contraEntrega = Boolean(domicilio?.contraEntrega)
  // Con un resultado ambiguo o una clave en uso no se edita nada: solo se reintenta o se abandona.
  const congelado = envio.enviando || envio.estado !== 'libre'
  // Los manejadores que llegan de una cola (escaneos) leen esto al ejecutarse, no al crearse.
  const congeladoAhora = useRef(false)
  congeladoAhora.current = congelado
  const lineasAhora = useRef([])
  lineasAhora.current = lineas
  const cotizacionAhora = useRef(null)
  cotizacionAhora.current = cotizacion
  const enviandoAhora = useRef(false)
  enviandoAhora.current = envio.enviando
  const sinConexion = !enLinea

  // --- Acciones sobre el carrito. Todas se ignoran con la venta «congelada» (enviando o con resultado ambiguo),
  // y cualquier cambio vacía los pagos porque dejan de cuadrar con el total. ---
  function cambiarLinea(claveLinea, cambios) {
    if (congeladoAhora.current) return
    setLineas((actuales) => actuales.map((l) => (l.clave === claveLinea ? { ...l, ...limitarCambios(l, cambios) } : l)))
    setPagos([])
  }

  function quitarLinea(claveLinea) {
    if (congeladoAhora.current) return
    const quedan = lineas.filter((l) => l.clave !== claveLinea)
    setLineas(quedan)
    setPagos([])
    // Un carrito vacío es otra venta: la clave se renueva.
    if (quedan.length === 0) vaciar()
  }

  /** Deja la caja lista para otra venta: limpia todo y renueva la clave de idempotencia. */
  function vaciar() {
    // Con un envío en vuelo no se renueva la clave ni se suelta el cuerpo guardado.
    if (enviandoAhora.current) return
    setLineas([])
    setCliente(null)
    setDomicilio(null)
    setCotizacion(null)
    setDescuentoTotal(SIN_DESCUENTO)
    setMotivoEncargo('')
    setPagos([])
    setMensaje(null)
    setAbandonando(false)
    setDialogo(null)
    setEpoca((n) => n + 1)
    envio.abandonar()
  }

  function cambiarCliente(nuevo) {
    if (congeladoAhora.current) return
    setCliente(nuevo)
    // El saldo a favor es de un cliente: con otro, esos pagos ya no valen.
    setPagos((actuales) => actuales.filter((p) => p.tipo !== 'SALDO_A_FAVOR'))
  }

  /** «Cambiar» del resumen: lleva la vista y el foco al bloque «Cliente», que en un portátil queda bajo los productos. */
  function irAlCliente() {
    bloqueCliente.current?.focus()
    bloqueCliente.current?.scrollIntoView?.({ block: 'start' })
  }

  function cambiarDomicilio(nuevo) {
    if (congeladoAhora.current) return
    setDomicilio(nuevo)
  }

  function cambiarMotivo(texto) {
    if (congeladoAhora.current) return
    setMotivoEncargo(texto)
  }

  function agregarDelCatalogo(producto) {
    if (congeladoAhora.current) return
    setLineas((actuales) => agregarProducto(actuales, producto, cotizacion?.productos))
    setPagos([])
  }

  /**
   * Pide la cotización y, si se puede cobrar, la pone en la caja: sus líneas, su cliente (que ya no se
   * cambia) y su aviso. Devuelve el texto del error, o null si quedó cargada. No toca la clave de
   * idempotencia: tras un 409 de vencida, volver a cargar es la misma venta con otros precios.
   */
  async function cargarCotizacion(numero, { reemplazar = false } = {}) {
    if (congeladoAhora.current) return 'Termina o abandona la venta en curso antes de cargar una cotización.'
    // 1. Se numera la carga para descartar respuestas tardías; 2. se consulta la cotización por su número;
    // 3. se valida su estado y se traduce a líneas del carrito; 4. se reemplaza el carrito y el cliente por los de la cotización.
    cargaN.current += 1
    const mia = cargaN.current
    const vigente = () => mia === cargaN.current && !congeladoAhora.current
    let detalle
    try {
      detalle = await api.cotizacionPorNumero(numero)
    } catch (error) {
      return vigente() ? textoDeFallo(error, 'consultar la cotización') : null
    }
    if (!vigente()) return null
    const previo = errorDeEstado(detalle)
    if (previo) return previo
    // Una respuesta tardía (el diálogo se cerró, otra carga empezó, la venta se congeló) no toca el carrito.
    if (!vigente()) return null
    if (!reemplazar && lineasAhora.current.length > 0) {
      return 'El carrito cambió mientras se cargaba la cotización. Vacíalo e inténtalo otra vez.'
    }
    const carga = cargaDeCotizacion(detalle)
    if (carga.error) return carga.error
    setLineas(carga.lineas)
    setCliente(carga.cliente)
    setCotizacion(carga.cotizacion)
    setDomicilio(null)
    setDescuentoTotal(SIN_DESCUENTO)
    setMotivoEncargo('')
    setPagos([])
    setMensaje(null)
    setEpoca((n) => n + 1)
    return null
  }

  /** Quita el vínculo con la cotización: las líneas se piden otra vez a los precios de hoy y sin tope. */
  async function quitarCotizacion() {
    if (congeladoAhora.current) return
    const quitada = cotizacionAhora.current
    setQuitandoCotizacion(true)
    setMensaje(null)
    try {
      // Los precios de hoy salen de UNA relectura del detalle, no de una petición por línea.
      let detalle
      try {
        detalle = await api.cotizacionPorNumero(quitada.numero)
      } catch (error) {
        // Sin red no se toca nada: ni el carrito ni la cotización.
        setMensaje(error instanceof ErrorApi
          ? textoDeFallo(error, 'consultar los precios de hoy')
          : 'No se pudieron consultar los precios de hoy. Revisa la conexión; la cotización sigue cargada.')
        return
      }
      // Si mientras tanto la venta cambió de cotización o se congeló, no se pisa nada.
      if (cotizacionAhora.current?.id !== quitada.id || congeladoAhora.current) return
      // Se parte de las líneas de AHORA: lo agregado mientras se consultaba queda como está.
      const { lineas: nuevas, perdidas } = lineasConPreciosDeHoy(lineasAhora.current, detalle)
      setLineas(nuevas)
      setCotizacion(null)
      setPagos([])
      setMensaje(perdidas.length ? `${perdidas.join(', ')} ya no está disponible y se quitó del carrito.` : null)
    } finally {
      setQuitandoCotizacion(false)
    }
  }

  /** Vuelve a pedir la cotización (por ejemplo tras un 409 de vencida) reemplazando el carrito con los precios vigentes. */
  async function volverACargar() {
    setMensaje(null)
    const fallo = await cargarCotizacion(cotizacion.numero, { reemplazar: true })
    if (fallo) setMensaje(fallo)
  }

  /** Envía la venta. Devuelve el texto del error, o null si quedó registrada. */
  async function enviar(autorizacion, pagosDeLaVenta = pagos) {
    pagoAgregadoSolo.current = null // ya se envió: el pago queda con la venta
    setMensaje(null)
    // 1. Se arma el cuerpo con la clave de idempotencia y se envía (con la autorización del administrador si hizo falta).
    // 2. Venta restaurada tras recargar: no hay carrito del que armar el recibo, solo se confirma el consecutivo.
    // 3. Venta nueva: se arma el recibo, se muestra y se deja la caja vacía.
    // 4. Si no, se interpreta el fallo: ignorado, descartada o mensaje para el cajero.
    const eraRestaurada = restaurada
    const resultado = await envio.enviar((clave) => armarSolicitud({
      claveIdempotencia: clave, cliente, lineas, descuentoTotal, pagos: pagosDeLaVenta, motivoEncargo, domicilio, cotizacion,
    }), autorizacion, motivos)
    if (resultado.venta && eraRestaurada) {
      // No hay carrito del que armar el recibo: se confirma la venta y su recibo se consulta aparte.
      setRegistrada({ consecutivo: resultado.venta.consecutivo, total: Number(resultado.venta.total) })
      setDialogo(null)
      setAbandonando(false)
      return null
    }
    if (resultado.venta) {
      setRecibo(armarRecibo({
        empresa: empresa.datos ?? {}, venta: resultado.venta, lineas, pagos: pagosDeLaVenta, cliente,
        cajero: sesion?.nombre ?? turno.cajero, domicilio,
      }))
      setDialogo(null)
      setLineas([])
      setCliente(null)
      setDomicilio(null)
      setCotizacion(null)
      setDescuentoTotal(SIN_DESCUENTO)
      setMotivoEncargo('')
      setPagos([])
      setAbandonando(false)
      setEpoca((n) => n + 1)
      return null
    }
    if (resultado.ignorado) return { ignorado: true }
    // Una venta restaurada que el servidor rechazó por otra causa que el PIN ya no se puede reintentar: se
    // cierra el diálogo y se dice por qué, en lugar de pedir el PIN una y otra vez.
    if (resultado.descartada) setDialogo(null)
    // Un error definitivo o una clave en uso no son un resultado ambiguo: la confirmación de
    // abandonar ya no corresponde y no debe reaparecer sola ante un ambiguo posterior.
    if (resultado.error !== MENSAJE_AMBIGUO) setAbandonando(false)
    if (resultado.error) setMensaje(resultado.error)
    return resultado.error ?? null
  }

  /** Cierra el PIN sin autorizar: si no se envió nada, el pago que «Cobrar» agregó solo se quita. */
  function cancelarPin() {
    if (pagoAgregadoSolo.current) setPagos(pagoAgregadoSolo.current)
    pagoAgregadoSolo.current = null
    setDialogo(null)
  }

  /** Botón «Cobrar»: si el descuento o la venta sin existencia exigen autorización y quien vende no es administrador, pide el PIN; si no, envía. */
  function iniciarCobro(pagosDelCobro = pagos) {
    // Con PIN el diálogo se abre ya con esos pagos en el estado; sin PIN se envían de una vez.
    if (necesitaPin) {
      // Si «Cobrar» acaba de agregar el pago, se recuerda cómo estaban los pagos por si se cancela el PIN.
      pagoAgregadoSolo.current = pagosDelCobro.length > pagos.length ? pagos : null
      setDialogo('pin')
    } else enviar(undefined, pagosDelCobro)
  }

  // «Reintentar» respeta lo mismo que «Cobrar»: bloqueos, pagos que cuadran y conexión.
  const puedeReintentar = restaurada
    ? !sinConexion && !envio.enviando
    : puedeCobrar({ bloqueo, vista, pagos, contraEntrega, sinConexion, enviando: envio.enviando || escaneando })

  if (registrada) {
    return (
      <div className="caja-recibo-pantalla">
        <div className="caja-recibo-acciones">
          <h2 ref={tituloRecibo} tabIndex={-1}>Venta registrada</h2>
          <p className="nota">
            La venta {registrada.consecutivo} por {PESOS.format(registrada.total)} quedó registrada. Como la página se
            recargó, el recibo se consulta en las ventas del turno.
          </p>
          <button type="button" className="boton" onClick={() => setRegistrada(null)}>Nueva venta</button>
        </div>
      </div>
    )
  }

  const imprimir = () => {
    setFalloImpresion(false)
    imprimirRecibo().catch(() => setFalloImpresion(true))
  }

  if (recibo) {
    return (
      <div className="caja-recibo-pantalla">
        <div className="caja-recibo-acciones">
          <h2 ref={tituloRecibo} tabIndex={-1}>Venta registrada</h2>
          <div className="caja-acciones">
            <button type="button" className="boton" onClick={imprimir}>Imprimir</button>
            <button type="button" className="boton secundario" onClick={() => { setImpreso(true); imprimir() }}>
              Descargar PDF
            </button>
            <button type="button" className="boton secundario" onClick={() => { setRecibo(null); setImpreso(false); setFalloImpresion(false) }}>
              Nueva venta
            </button>
          </div>
          {impreso && <p className="nota">En el cuadro de impresión elige «Guardar como PDF» como destino.</p>}
          {falloImpresion && <Aviso tipo="peligro">No se pudo abrir la impresión. Intenta de nuevo.</Aviso>}
        </div>
        <ReciboImprimible recibo={recibo} logo={logo} />
      </div>
    )
  }

  return (
    <>
      <div className="caja-rejilla">
        <div className="caja-columna-principal">
          {/* Un fieldset deshabilitado apaga todo lo de dentro mientras la venta está congelada. Las tarjetas
              van en un div y no como hijas directas del fieldset: así Chromium dejaba en blanco «Productos»
              (contenedor de consultas de tamaño) cuando «Cliente» se volvía a montar al cargar una cotización (H-1). */}
          <fieldset className="caja-congelable" disabled={congelado}>
            <div className="caja-secciones">
              <TarjetaSeccion numero="01" titulo="Productos" descripcion="Escanea o busca y agrega los artículos de esta venta.">
                <CargarCotizacion
                  cotizacion={cotizacion} hayLineas={lineas.length > 0} alCargar={cargarCotizacion} alCancelar={() => { cargaN.current += 1 }}
                  alQuitar={quitarCotizacion} quitando={quitandoCotizacion}
                />
                <BuscadorProducto
                  conCuadricula entradaRef={buscador} alAgregar={agregarDelCatalogo} alCambiarPendientes={(n) => setEscaneando(n > 0)}
                  // Con una cotización vigente, un producto cotizado se vende al precio congelado aunque hoy no tenga precio.
                  sePuedeVender={(p) => p.vendible || Boolean(cotizacion?.productos?.[p.id]?.congelado)}
                />
                <Carrito
                  lineas={lineas} vista={vista} alCambiar={cambiarLinea} alQuitar={quitarLinea}
                  descuentoTotal={descuentoTotal}
                  alCambiarDescuentoTotal={(d) => { if (congeladoAhora.current) return; setDescuentoTotal(d); setPagos([]) }}
                  motivoEncargo={motivoEncargo} alCambiarMotivo={cambiarMotivo}
                />
              </TarjetaSeccion>
              <DatosCliente
                numero="02" seccionRef={bloqueCliente}
                key={epoca} cliente={cliente} alCambiarCliente={cambiarCliente}
                domicilio={domicilio} alCambiarDomicilio={cambiarDomicilio}
                bloqueadoPor={cotizacion && `El cliente es el de la cotización ${cotizacion.numero}. Para cambiarlo, quita la cotización.`}
              />
            </div>
          </fieldset>
        </div>

        <div className="caja-columna-resumen">
          {envio.estado === 'ambiguo' && (
            <Aviso tipo="aviso">
              {MENSAJE_AMBIGUO}
              {restaurada && ' La página se recargó con esta venta a medias: reintenta y quedará registrada una sola vez.'}
              <span className="caja-acciones">
                <button type="button" className="boton" disabled={!puedeReintentar} onClick={() => iniciarCobro()}>
                  Reintentar el cobro
                </button>
                <button type="button" className="boton secundario" disabled={envio.enviando} onClick={() => setAbandonando(true)}>
                  Abandonar esta venta
                </button>
              </span>
            </Aviso>
          )}
          {envio.estado === 'ambiguo' && abandonando && (
            <Confirmacion
              pregunta="¿Abandonar esta venta sin saber si se registró?"
              detalle="Si el cobro sí se registró, el cliente podría quedar cobrado y la venta tendría que revisarse en las ventas del turno. Si no estás segura, reintenta."
              textoConfirmar="Sí, abandonar" textoCancelar="Seguir reintentando" enviando={envio.enviando}
              alConfirmar={vaciar} alCancelar={() => setAbandonando(false)}
            />
          )}
          {envio.estado === 'claveEnUso' && (
            <>
              <Aviso tipo="peligro">{mensaje}</Aviso>
              <button type="button" className="boton" onClick={vaciar}>Empezar otra venta</button>
            </>
          )}
          {envio.estado === 'libre' && mensaje && !dialogo && <Aviso tipo="peligro">{mensaje}</Aviso>}
          {envio.estado === 'libre' && cotizacion && VENCIO_MIENTRAS_COBRABAS.test(mensaje ?? '') && (
            <button type="button" className="boton" onClick={volverACargar}>Volver a cargar</button>
          )}

          <Cobro
            cargandoMedios={medios.cargando} vista={vista} medios={medios.datos ?? []} saldo={saldo} medioSaldoId={medioSaldoId} pagos={pagos} alCambiarPagos={setPagos}
            bloqueo={bloqueo} contraEntrega={contraEntrega} sinConexion={sinConexion}
            enviando={envio.enviando} congelado={congelado} esperando={escaneando} alCobrar={(pagosDelCobro) => iniciarCobro(pagosDelCobro)}
            cliente={cliente} alCambiarCliente={irAlCliente}
            antesDelDesglose={<TicketVenta lineas={lineas} vista={vista} alQuitar={quitarLinea} deshabilitado={congelado} />}
          />
        </div>
      </div>

      {dialogo === 'pin' && (
        <DialogoPin motivos={motivos} alConfirmar={enviar} alCerrar={cancelarPin} />
      )}
    </>
  )
}

/**
 * La caja: vender y cobrar en el mostrador (RF-41 a RF-45, RF-66). Sin turno abierto
 * pide abrirlo. Necesita internet: sin conexión no cobra nada a medias.
 */
export default function Caja() {
  const turno = useDatos(() => turnoActual())
  const [abierto, setAbierto] = useState(null)
  const actual = abierto ?? turno.datos

  // Una sola decisión de qué mostrar: cargando, sin permiso, error, sin turno (abrirlo) o la venta.
  let cuerpo
  if (turno.cargando) cuerpo = <EstadoCarga />
  else if (turno.sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (turno.error) cuerpo = <EstadoError error={turno.error} alReintentar={turno.recargar} />
  else if (!actual) cuerpo = <AbrirTurno alAbrir={setAbierto} />
  else cuerpo = <Venta turno={actual} />

  return (
    <div className="contenido seccion-caja">
      <EncabezadoPagina
        etiqueta="Ventas"
        titulo="Caja"
        subtitulo={actual?.cajero ? `Turno de ${actual.cajero} · base ${PESOS.format(actual.baseEfectivo)}` : 'Vender y cobrar en el mostrador.'}
        acciones={actual && (
          <>
            <Link to="/caja/mis-cierres" className="boton secundario enlace-boton">Mis cierres</Link>
            <Link to="/caja/cierre" className="boton secundario enlace-boton">Cerrar turno</Link>
          </>
        )}
      />
      {/* El aviso «Sin conexión» general lo pinta el armazón; aquí solo se apaga «Cobrar» (ver Cobro). */}
      {cuerpo}
    </div>
  )
}
