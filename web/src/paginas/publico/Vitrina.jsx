import { useCallback, useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router'
import Icono from '../../componentes/comun/Icono.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import { PESOS } from '../../servicios/formato.js'
import { CatalogoNoDisponible, portada, productos, urlImagen, urlLogo } from '../../servicios/vitrina.js'
import '../../estilos/vitrina.css'

const TONOS = ['morado', 'verde', 'naranja', 'azul']
const ESPERA_BUSQUEDA_MS = 300
const MAXIMO_BUSQUEDA = 60

/** Pone un `<meta>` en el `<head>` mientras la página está montada y lo quita al salir. */
function useMeta(nombre, contenido) {
  useEffect(() => {
    const meta = document.createElement('meta')
    meta.name = nombre
    meta.content = contenido
    document.head.appendChild(meta)
    return () => meta.remove()
  }, [nombre, contenido])
}

/** Precio de contado con impuestos incluidos, o la invitación a preguntar cuando el servidor no lo da. */
function Precio({ valor }) {
  if (valor === null || valor === undefined) return <p className="vitrina-precio vitrina-precio--consulta">Pregunta el precio</p>
  return <p className="vitrina-precio cifra">{PESOS.format(Number(valor)).replaceAll(String.fromCharCode(160), ' ')}</p>
}

function Tarjeta({ clave, producto }) {
  const [fallo, setFallo] = useState(false)
  const tono = TONOS[Number(producto.productoId) % TONOS.length] ?? TONOS[0]
  return (
    <article className={`vitrina-tarjeta${producto.disponible ? '' : ' vitrina-tarjeta--agotado'}`}>
      <div className={`vitrina-foto vitrina-foto--${tono}`}>
        {producto.tieneImagen && !fallo
          ? <img src={urlImagen(clave, producto.productoId)} alt={producto.nombre} loading="lazy" onError={() => setFallo(true)} />
          : <Icono nombre="box" tamano={36} />}
      </div>
      <div className="vitrina-cuerpo">
        <p className="vitrina-categoria">{producto.categoria}</p>
        <h2 className="vitrina-nombre">{producto.nombre}</h2>
        {producto.presentacion && <p className="vitrina-presentacion">{producto.presentacion}</p>}
        <Precio valor={producto.precio} />
        <p className={`vitrina-estado ${producto.disponible ? 'vitrina-estado--si' : 'vitrina-estado--no'}`}>
          {producto.disponible ? 'Disponible' : 'Agotado'}
        </p>
      </div>
    </article>
  )
}

/**
 * Vitrina pública de un negocio: la página que abre el QR. Sin sesión, pensada primero para el celular.
 * Si la clave no sirve dice una sola cosa («no disponible»), sin explicar la causa.
 */
function VitrinaDeClave({ clave }) {
  useMeta('referrer', 'no-referrer')
  useMeta('robots', 'noindex')

  const [cabecera, setCabecera] = useState(null)
  const [estado, setEstado] = useState('cargando') // cargando | abierto | no-disponible | error
  const [error, setError] = useState(null)
  const [busqueda, setBusqueda] = useState('')
  const [texto, setTexto] = useState('')
  const [categoria, setCategoria] = useState(null)
  const [lista, setLista] = useState([])
  const [total, setTotal] = useState(0)
  // El servidor cuenta las páginas desde 0.
  const [pagina, setPagina] = useState(0)
  const [cargando, setCargando] = useState(false)
  const [errorLista, setErrorLista] = useState(null)
  const [intento, setIntento] = useState(0)
  const [logoFallo, setLogoFallo] = useState(false)
  const solicitud = useRef(0)
  // Lo último que se pidió: «Reintentar» repite eso mismo y no adivina la página.
  const ultimaIntencion = useRef({ n: 0, reemplazar: true })

  useEffect(() => {
    document.title = 'Catálogo'
    return () => { document.title = 'SGIP' }
  }, [])

  // La portada: nombre, logo y categorías.
  useEffect(() => {
    let vigente = true
    setEstado('cargando')
    portada(clave).then((datos) => {
      if (!vigente) return
      setCabecera(datos)
      setEstado('abierto')
      document.title = `${datos.negocio} · Catálogo`
    }).catch((e) => {
      if (!vigente) return
      if (e instanceof CatalogoNoDisponible) setEstado('no-disponible')
      else { setError(e); setEstado('error') }
    })
    return () => { vigente = false }
  }, [clave, intento])

  // La búsqueda espera a que se deje de teclear para no pedir una vez por letra.
  useEffect(() => {
    const id = setTimeout(() => setBusqueda(texto.trim()), ESPERA_BUSQUEDA_MS)
    return () => clearTimeout(id)
  }, [texto])

  const pedirPagina = useCallback((n, reemplazar) => {
    const numero = ++solicitud.current
    ultimaIntencion.current = { n, reemplazar }
    setCargando(true)
    setErrorLista(null)
    productos(clave, { busqueda, categoria, pagina: n }).then((datos) => {
      if (numero !== solicitud.current) return
      setLista((previa) => (reemplazar ? datos.elementos : [...previa, ...datos.elementos]))
      setTotal(datos.total)
      setPagina(datos.pagina)
    }).catch((e) => {
      if (numero !== solicitud.current) return
      if (e instanceof CatalogoNoDisponible) setEstado('no-disponible')
      else setErrorLista(e)
    }).finally(() => {
      if (numero === solicitud.current) setCargando(false)
    })
  }, [clave, busqueda, categoria])

  // Cambiar un filtro vuelve a la primera página (0).
  useEffect(() => {
    if (estado !== 'abierto') return
    // Con otro filtro la lista anterior ya no vale: se vacía antes de pedir.
    setLista([])
    setTotal(0)
    pedirPagina(0, true)
  }, [estado, pedirPagina])

  if (estado === 'no-disponible') {
    return (
      <main className="vitrina vitrina--aparte">
        <h1 className="vitrina-aviso">Este catálogo no está disponible</h1>
      </main>
    )
  }
  if (estado === 'cargando') return <main className="vitrina vitrina--aparte"><EstadoCarga /></main>
  if (estado === 'error') {
    return <main className="vitrina vitrina--aparte"><EstadoError error={error} alReintentar={() => setIntento((n) => n + 1)} /></main>
  }

  const quedan = lista.length < total
  const hayFiltro = busqueda !== '' || categoria !== null
  const primeraCarga = cargando && lista.length === 0
  return (
    <div className="vitrina">
      <header className="vitrina-cabecera">
        <div className="vitrina-cabecera-interior">
          {cabecera.tieneLogo && !logoFallo && <img className="vitrina-logo" src={urlLogo(clave)} alt="" onError={() => setLogoFallo(true)} />}
          <h1 className="vitrina-negocio">{cabecera.negocio}</h1>
        </div>
      </header>
      <main className="vitrina-principal">
        <div className="vitrina-filtros">
          <label className="vitrina-buscar">
            <span className="vitrina-buscar-etiqueta">Buscar producto</span>
            <span className="vitrina-buscar-caja">
              <Icono nombre="search" tamano={18} />
              <input type="search" role="searchbox" value={texto} maxLength={MAXIMO_BUSQUEDA} placeholder="Buscar por nombre" onChange={(e) => setTexto(e.target.value)} />
            </span>
          </label>
          {cabecera.categorias.length > 0 && (
            <div className="vitrina-pildoras" role="group" aria-label="Categorías">
              <button type="button" className="vitrina-pildora" aria-pressed={categoria === null} onClick={() => setCategoria(null)}>Todos</button>
              {cabecera.categorias.map((c) => (
                <button key={c.categoriaId} type="button" className="vitrina-pildora" aria-pressed={categoria === c.categoriaId} onClick={() => setCategoria(c.categoriaId)}>{c.nombre}</button>
              ))}
            </div>
          )}
        </div>

        <div aria-live="polite">
          {primeraCarga && <EstadoCarga mensaje="Cargando productos…" />}
          {!cargando && !errorLista && lista.length === 0 && (
            <p className="vitrina-vacio">{hayFiltro ? 'No encontramos productos con esa búsqueda.' : 'Este negocio aún no tiene productos publicados.'}</p>
          )}
        </div>
        <p className="oculto-visualmente" role="status">
          {!cargando && !errorLista && total > 0 ? (total === 1 ? '1 producto' : `${total} productos`) : ''}
        </p>
        {errorLista && <EstadoError error={errorLista} alReintentar={() => pedirPagina(ultimaIntencion.current.n, ultimaIntencion.current.reemplazar)} />}

        {lista.length > 0 && (
          <div className="vitrina-rejilla">
            {lista.map((p) => <Tarjeta key={p.productoId} clave={clave} producto={p} />)}
          </div>
        )}
        {quedan && !errorLista && lista.length > 0 && (
          <button type="button" className="boton secundario vitrina-mas" disabled={cargando} onClick={() => pedirPagina(pagina + 1, false)}>
            {cargando ? 'Cargando…' : 'Ver más'}
          </button>
        )}
      </main>
      <footer className="vitrina-pie">Catálogo hecho con SGIP</footer>
    </div>
  )
}

/** Con otra clave se parte de cero: la `key` descarta filtros, lista y portada de la anterior. */
export default function Vitrina() {
  const { clave } = useParams()
  return <VitrinaDeClave key={clave} clave={clave} />
}
