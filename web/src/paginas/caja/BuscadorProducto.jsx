import { useEffect, useRef, useState } from 'react'
import Aviso from '../../componentes/comun/Aviso.jsx'
import { BusquedaAgotada, productoPorCodigo, productosPorTexto } from '../../servicios/api/caja.js'
import { PESOS } from '../../servicios/formato.js'
import '../../estilos/caja.css'
import Dialogo from './Dialogo.jsx'

// Formatos que reconoce la cámara (API BarcodeDetector del navegador): los de barras y el QR (RF-18), y cada cuánto se mira un cuadro.
const FORMATOS = ['ean_13', 'ean_8', 'upc_a', 'upc_e', 'code_128', 'code_39', 'qr_code']
const CADA_CUANTO_MIRA = 400
// Búsqueda mientras se escribe: desde cuántos caracteres, cuánto se espera tras la última tecla y cuántas tarjetas se muestran con el campo vacío.
const MINIMO_PARA_BUSCAR = 2
const ESPERA_AL_ESCRIBIR = 250
const MAXIMO_EN_CUADRICULA = 12
// Cada cuánto se vuelve a pedir la cuadrícula al vaciar el campo: un lector que escanea sin parar no la pide cada vez.
const VIGENCIA_DE_LA_CUADRICULA = 20_000

/** La cámara se ofrece solo si el navegador sabe leer códigos de barras. */
function haySoporteDeCamara() {
  return typeof window !== 'undefined' && 'BarcodeDetector' in window
    && Boolean(navigator.mediaDevices?.getUserMedia)
}

/**
 * La cámara en un diálogo: lee el primer código que vea con el `BarcodeDetector`
 * del navegador (sin librerías) y lo entrega. Al cerrarse apaga la cámara.
 */
function DialogoCamara({ alLeer, alCerrar }) {
  const video = useRef(null)
  const [fallo, setFallo] = useState(null)
  // La lectura vive en un ref: si cambiara con cada pintado, la cámara se reiniciaría.
  const leer = useRef(alLeer)
  leer.current = alLeer

  useEffect(() => {
    let cerrado = false
    let flujo = null
    let temporizador = null
    let mirando = false

    // 1. Se crea el detector y se abre la cámara trasera. 2. Si el diálogo se cerró mientras tanto, se apaga el flujo.
    // 3. Cada 400 ms se intenta leer un código del video; al leer uno se detiene y se entrega.
    async function arrancar() {
      try {
        // El detector rechaza un formato que la plataforma no lee (algunas no leen QR): se piden solo los que lee,
        // para que la falta de uno no apague la lectura de los demás.
        const soportados = await window.BarcodeDetector.getSupportedFormats?.()
        const formatos = soportados ? FORMATOS.filter((f) => soportados.includes(f)) : FORMATOS
        if (formatos.length === 0) {
          if (!cerrado) setFallo('Este navegador no sabe leer códigos con la cámara. Escribe el código o usa el lector.')
          return
        }
        const detector = new window.BarcodeDetector({ formats: formatos })
        flujo = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
        if (cerrado) {
          flujo.getTracks().forEach((t) => t.stop())
          return
        }
        if (video.current) video.current.srcObject = flujo
        temporizador = setInterval(async () => {
          if (mirando || cerrado) return
          mirando = true
          try {
            const codigos = await detector.detect(video.current)
            // Un QR puede traer espacios o un salto de línea al final; uno en blanco no es una lectura.
            const leido = codigos?.[0]?.rawValue?.trim()
            if (leido && !cerrado) {
              cerrado = true
              clearInterval(temporizador)
              leer.current(leido)
            }
          } catch {
            // Un cuadro que no se pudo leer no es un fallo: se mira el siguiente.
          } finally {
            mirando = false
          }
        }, CADA_CUANTO_MIRA)
      } catch {
        if (!cerrado) setFallo('No pudimos abrir la cámara. Revisa el permiso del navegador o escribe el código.')
      }
    }
    arrancar()
    return () => {
      cerrado = true
      clearInterval(temporizador)
      flujo?.getTracks().forEach((t) => t.stop())
    }
  }, [])

  return (
    <Dialogo titulo="Escanear con la cámara" alCerrar={alCerrar}>
      {fallo
        ? <p role="alert" className="caja-error-texto">{fallo}</p>
        : <p className="nota">Apunta al código de barras o QR. Se lee solo.</p>}
      <video ref={video} className="caja-video" autoPlay playsInline muted aria-hidden="true" />
      <div className="caja-acciones">
        <button type="button" className="boton secundario" onClick={alCerrar}>Cerrar</button>
      </div>
    </Dialogo>
  )
}

/**
 * El campo de la caja: un lector de código de barras es un teclado que escribe
 * el código y pulsa Enter, así que Enter busca por código. Si no existe, se
 * ofrece buscar por nombre. La caja no crea productos: los crea el administrador en el catálogo.
 */
export default function BuscadorProducto({
  alAgregar, entradaRef, alCambiarPendientes, sePuedeVender = (producto) => producto.vendible, conCuadricula = false,
}) {
  const propia = useRef(null)
  const campo = entradaRef ?? propia
  const [texto, setTexto] = useState('')
  const [pendientes, setPendientes] = useState(0)
  // Los códigos que no existen se quedan a la vista hasta que alguien los atienda o los descarte.
  const [desconocidos, setDesconocidos] = useState([])
  // Los que no se pudieron consultar (tiempo agotado): se ven igual y se pueden reintentar.
  const [sinConsultar, setSinConsultar] = useState([])
  // Los resultados de buscar por nombre, uno por cada texto buscado: [{ codigo, productos, deLoEscrito }].
  // `deLoEscrito` quiere decir que salieron solos, porque lo escrito no era un código, y llevan su línea.
  const [grupos, setGrupos] = useState([])
  // Cada búsqueda por nombre lleva su número. Solo sirve para no mostrar un resultado atrasado o ya
  // descartado: un código sin encontrar siempre acaba en `desconocidos` o en pantalla, nunca se pierde.
  // Control de carreras: cada búsqueda lleva un número; solo se muestra la más nueva de cada texto y se descartan las cerradas.
  const orden = useRef(0)
  const mostrada = useRef({}) // por texto: la búsqueda más nueva cuyo resultado ya se mostró
  const anulada = useRef({}) // por texto: hasta qué búsqueda se descartó
  // Búsqueda en vivo: lo que coincide con lo escrito (`{ texto, productos }`) y los productos para empezar a vender (campo vacío).
  const [coincidencias, setCoincidencias] = useState(null)
  const [inicial, setInicial] = useState([])
  const cuadriculaPedida = useRef(null) // cuándo se pidió la cuadrícula por última vez
  const enCuadricula = useRef(0)
  const enVivo = useRef(0) // número de la búsqueda en vivo más nueva: una respuesta con otro número se descarta
  const [aviso, setAviso] = useState(null)
  const [fallo, setFallo] = useState(null)
  const [camara, setCamara] = useState(false)
  const camaraUsada = useRef(false)
  // Los códigos se procesan de uno en uno y en el orden en que se leyeron: un lector puede
  // mandar el segundo antes de que el servidor responda el primero, y ninguno se pierde.
  // Los códigos (de un lector que escribe muy rápido) se procesan uno tras otro en esta cola, sin perder ninguno.
  const cola = useRef(Promise.resolve())

  // Al cerrar la cámara el foco vuelve al buscador, como con cualquier diálogo.
  useEffect(() => {
    if (camara) camaraUsada.current = true
    else if (camaraUsada.current) campo.current?.focus()
  }, [camara, campo])

  // Avisa a la pantalla si quedan escaneos sin atender: no se cobra con códigos a medio buscar.
  // Un escaneo en vuelo agrega con la función de AHORA, no con la que había al leerlo (la caja la cambia, por
  // ejemplo, al cargar una cotización).
  const agregar = useRef(alAgregar)
  agregar.current = alAgregar
  const vendible = useRef(sePuedeVender)
  vendible.current = sePuedeVender
  const avisar = useRef(alCambiarPendientes)
  avisar.current = alCambiarPendientes
  useEffect(() => { avisar.current?.(pendientes) }, [pendientes])

  // Mientras se escribe: desde 2 caracteres y 250 ms sin teclear se buscan las coincidencias. Cada cambio
  // invalida la búsqueda anterior, así una respuesta atrasada nunca pisa a la nueva. Un fallo aquí es
  // silencioso: Enter y «Buscar» siguen disponibles.
  const buscado = texto.trim()
  useEffect(() => {
    const numero = ++enVivo.current
    let temporizador = null
    if (buscado.length >= MINIMO_PARA_BUSCAR) {
      temporizador = setTimeout(() => {
        productosPorTexto(buscado)
          .then((lista) => { if (numero === enVivo.current) setCoincidencias({ texto: buscado, productos: Array.isArray(lista) ? lista : [] }) })
          .catch(() => { if (numero === enVivo.current) setCoincidencias(null) })
      }, ESPERA_AL_ESCRIBIR)
    } else {
      setCoincidencias(null)
    }
    return () => { clearTimeout(temporizador); enVivo.current++ }
  }, [buscado])

  // Con el campo vacío se piden los productos para empezar a vender, sin repetir la petición en cada escaneo
  // (vale unos segundos). Esta petición lleva su propio número: escribir una letra no la descarta.
  const vacio = buscado === ''
  useEffect(() => {
    if (!conCuadricula || !vacio) return
    if (cuadriculaPedida.current !== null && Date.now() - cuadriculaPedida.current <= VIGENCIA_DE_LA_CUADRICULA) return
    cuadriculaPedida.current = Date.now()
    const numero = ++enCuadricula.current
    productosPorTexto('')
      .then((lista) => {
        if (numero === enCuadricula.current) setInicial((Array.isArray(lista) ? lista : []).slice(0, MAXIMO_EN_CUADRICULA))
      })
      .catch(() => {}) // la marca de tiempo se conserva: un servidor caído no recibe una petición por escaneo
  }, [vacio, conCuadricula])

  /** Desde una coincidencia o una tarjeta: agrega, vacía el campo y deja el foco listo para el siguiente. */
  function agregarDeLaLista(producto) {
    agregar.current(producto)
    setTexto('')
    campo.current?.focus()
  }

  const olvidar = (codigo) => setDesconocidos((lista) => lista.filter((c) => c !== codigo))

  /** Quita los resultados de un texto y hace que una búsqueda suya aún en vuelo no los traiga de vuelta. */
  function cerrarGrupo(codigo) {
    anulada.current[codigo] = orden.current
    setGrupos((lista) => lista.filter((g) => g.codigo !== codigo))
  }

  /** Muestra los resultados de la búsqueda `numero` si ni se descartaron ni hay una más nueva ya a la vista. */
  function mostrar(codigo, productos, deLoEscrito, numero) {
    if (numero <= (anulada.current[codigo] ?? 0) || numero <= (mostrada.current[codigo] ?? 0)) return
    mostrada.current[codigo] = numero
    setGrupos((lista) => [...lista.filter((g) => g.codigo !== codigo), { codigo, productos, deLoEscrito }])
  }

  /** Desde la lista de resultados: agrega y da por atendido el código que se buscó por nombre. */
  function agregarDeResultados(producto, codigo) {
    agregar.current(producto)
    olvidar(codigo)
    cerrarGrupo(codigo)
    campo.current?.focus()
  }

  /**
   * Lo escrito no era un código: se busca por nombre y, si hay coincidencias, se muestran ya, sin otro clic.
   * Solo si tampoco hay (o la búsqueda falla) queda la advertencia del código, que se atiende a mano.
   * Va aparte de la cola de escaneos, para que una respuesta lenta no frene al lector, pero cuenta como
   * pendiente: no se cobra mientras siga en vuelo.
   */
  async function buscarSinCodigo(codigo) {
    const numero = ++orden.current
    setPendientes((n) => n + 1)
    try {
      let coincidencias = null
      try {
        coincidencias = await productosPorTexto(codigo)
      } catch {
        // Se queda como código desconocido, con su botón para volver a intentarlo.
      }
      if (coincidencias?.length > 0) mostrar(codigo, coincidencias, true, numero)
      else setDesconocidos((lista) => (lista.includes(codigo) ? lista : [...lista, codigo]))
    } finally {
      setPendientes((n) => n - 1)
    }
  }

  /**
   * Procesa un código escrito o escaneado: 1. lo busca por código exacto; 2. si no existe, prueba por texto;
   * 3. si existe pero no es vendible, avisa el motivo; 4. si es vendible, lo agrega al carrito.
   * Un tiempo de espera agotado se anota como «sin consultar» para reintentar.
   */
  async function procesar(codigo) {
    setAviso(null)
    setFallo(null)
    try {
      const producto = await productoPorCodigo(codigo)
      if (!producto) {
        buscarSinCodigo(codigo)
      } else if (!vendible.current(producto)) {
        setAviso(producto.motivoNoVendible || 'Este producto no se puede vender.')
        campo.current?.focus()
      } else {
        agregar.current(producto)
        campo.current?.focus()
      }
    } catch (error) {
      if (error instanceof BusquedaAgotada) {
        setSinConsultar((lista) => (lista.includes(codigo) ? lista : [...lista, codigo]))
      } else {
        setFallo(error.message || 'No se pudo buscar. Inténtalo otra vez.')
      }
    }
  }

  /** Lee el código y deja el campo vacío al instante; la búsqueda se hace en la cola. */
  function encolar(codigo) {
    const limpio = codigo.trim()
    if (!limpio) return
    setPendientes((n) => n + 1)
    cola.current = cola.current
      .then(() => procesar(limpio))
      .finally(() => setPendientes((n) => n - 1))
  }

  /** Búsqueda explícita por nombre (botón «Buscar por nombre»): muestra todas las coincidencias. */
  async function buscarPorNombre(codigo) {
    setFallo(null)
    const numero = ++orden.current
    try {
      mostrar(codigo, await productosPorTexto(codigo), false, numero)
    } catch (error) {
      setFallo(error.message || 'No se pudo buscar. Inténtalo otra vez.')
    }
  }

  /** Enter en el campo: vacía el texto y encola lo escrito (así se puede seguir escaneando de inmediato). */
  function enviar(evento) {
    evento.preventDefault()
    const codigo = texto
    setTexto('')
    encolar(codigo)
  }

  return (
    <section className="caja-buscador" aria-label="Búsqueda de productos" aria-busy={pendientes > 0}>
      <form onSubmit={enviar} className="caja-buscador-fila">
        <div className="campo">
          <label htmlFor="caja-buscar"><span>Buscar producto o escanear código</span></label>
          <input
            id="caja-buscar" ref={campo} type="text" inputMode="search" autoComplete="off"
            enterKeyHint="search" value={texto} onChange={(e) => setTexto(e.target.value)}
          />
        </div>
        <button type="submit" className="boton">Buscar</button>
        {haySoporteDeCamara() && (
          <button type="button" className="boton secundario" onClick={() => setCamara(true)}>
            Escanear con la cámara
          </button>
        )}
      </form>

      {aviso && <Aviso tipo="aviso">{aviso}</Aviso>}
      {fallo && <Aviso tipo="peligro">{fallo}</Aviso>}

      {sinConsultar.map((codigo) => (
        <div className="caja-no-encontrado" key={codigo}>
          <Aviso tipo="aviso">No se pudo consultar el código {codigo}. Intente de nuevo.</Aviso>
          <div className="caja-acciones">
            <button
              type="button" className="boton secundario" aria-label={`Reintentar el código ${codigo}`}
              onClick={() => { setSinConsultar((lista) => lista.filter((c) => c !== codigo)); encolar(codigo) }}
            >
              Reintentar
            </button>
            <button
              type="button" className="enlace" aria-label={`Descartar el código ${codigo}`}
              onClick={() => setSinConsultar((lista) => lista.filter((c) => c !== codigo))}
            >
              Descartar
            </button>
          </div>
        </div>
      ))}

      {desconocidos.map((codigo) => (
        <div className="caja-no-encontrado" key={codigo}>
          <Aviso tipo="aviso">No encontramos ese código: {codigo}.</Aviso>
          <div className="caja-acciones">
            <button
              type="button" className="boton secundario" aria-label={`Buscar por nombre el código ${codigo}`}
              onClick={() => buscarPorNombre(codigo)}
            >
              Buscar por nombre
            </button>
            <button type="button" className="enlace" aria-label={`Descartar el código ${codigo}`} onClick={() => olvidar(codigo)}>
              Descartar
            </button>
          </div>
        </div>
      ))}

      {/* Siempre en la página, vacía si no hay nada que decir: así el lector de pantalla anuncia lo que aparece. */}
      <div role="status" aria-label="Búsqueda por nombre" className="caja-estado-busqueda">
        {grupos.filter((g) => g.deLoEscrito).map((g) => (
          <p key={g.codigo} className="nota">No es un código; estos productos coinciden con "{g.codigo}".</p>
        ))}
      </div>

      {grupos.map((g) => (
        <div className="caja-grupo" key={g.codigo}>
          {g.productos.length === 0
            ? <p className="nota">No hay productos con ese nombre.</p>
            : (
              <ul className="caja-resultados" aria-label="Resultados de la búsqueda">
                {g.productos.map((p) => (
                  <li key={p.id}>
                    <span>
                      <strong>{p.nombre}</strong>
                      <span className="sub-linea">{p.codigo}{p.presentacion ? ` · ${p.presentacion}` : ''} · {p.existencia} en existencia</span>
                      {!sePuedeVender(p) && <span className="sub-linea">{p.motivoNoVendible}</span>}
                    </span>
                    <button
                      type="button" className="boton secundario" disabled={!sePuedeVender(p)}
                      aria-label={`Agregar ${p.nombre}`} onClick={() => agregarDeResultados(p, g.codigo)}
                    >
                      Agregar
                    </button>
                  </li>
                ))}
              </ul>
            )}
          <button
            type="button" className="enlace" aria-label={`Descartar los resultados de ${g.codigo}`}
            onClick={() => cerrarGrupo(g.codigo)}
          >
            Descartar
          </button>
        </div>
      ))}

      <p role="status" aria-label="Estado de la búsqueda" className="oculto-visualmente">
        {coincidencias && (coincidencias.productos.length === 0
          ? `No hay productos que coincidan con «${coincidencias.texto}».`
          : `${coincidencias.productos.length} ${coincidencias.productos.length === 1 ? 'coincidencia' : 'coincidencias'}.`)}
      </p>

      {/* Con resultados de Enter o de «Buscar por nombre» a la vista no se repiten los mismos botones «Agregar». */}
      {grupos.length === 0 && coincidencias && coincidencias.productos.length > 0 && (
        <ul className="caja-resultados" aria-label="Coincidencias con lo escrito">
          {coincidencias.productos.map((p) => (
            <li key={p.id}>
              <span>
                <strong>{p.nombre}</strong>
                <span className="sub-linea">{p.codigo}{p.presentacion ? ` · ${p.presentacion}` : ''} · {p.existencia} en existencia</span>
                {!sePuedeVender(p) && <span className="sub-linea">{p.motivoNoVendible}</span>}
              </span>
              <button
                type="button" className="boton secundario" disabled={!sePuedeVender(p)}
                aria-label={`Agregar ${p.nombre}`} onClick={() => agregarDeLaLista(p)}
              >
                Agregar
              </button>
            </li>
          ))}
        </ul>
      )}

      {conCuadricula && texto.trim() === '' && grupos.length === 0 && inicial.length > 0 && (
        <ul className="caja-cuadricula" aria-label="Productos para empezar a vender">
          {inicial.map((p) => {
            const vendible = sePuedeVender(p)
            return (
              <li key={p.id}>
                {/* aria-disabled y no disabled: la tarjeta sigue en el orden del teclado y su motivo se anuncia.
                    Sin aria-label: el nombre sale de lo que se ve, más «Agregar» oculto delante. Los espacios separan
                    las palabras en ese nombre; en pantalla no ocupan sitio. */}
                <button
                  type="button" className="caja-tarjeta-producto" aria-disabled={!vendible || undefined}
                  onClick={() => { if (vendible) agregarDeLaLista(p) }}
                >
                  <span className="oculto-visualmente">Agregar</span>{' '}
                  <strong className="caja-tarjeta-nombre">{p.nombre}</strong>{' '}
                  <span className="caja-tarjeta-codigo">{p.codigo}</span>{' '}
                  {vendible && typeof p.precio === 'number'
                    ? <span className="caja-tarjeta-precio cifra">{PESOS.format(p.precio)}</span>
                    : <span className="caja-tarjeta-motivo">{p.motivoNoVendible || 'No se puede vender'}</span>}
                </button>
              </li>
            )
          })}
        </ul>
      )}

      {camara && (
        <DialogoCamara
          alCerrar={() => setCamara(false)}
          alLeer={(codigo) => { setCamara(false); encolar(codigo) }}
        />
      )}
    </section>
  )
}
