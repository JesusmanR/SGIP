import { useRef, useState } from 'react'
import Aviso from '../componentes/comun/Aviso.jsx'
import CodigoQr from '../componentes/CodigoQr.jsx'
import Confirmacion from '../componentes/comun/Confirmacion.jsx'
import EncabezadoPagina from '../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../componentes/comun/EstadoError.jsx'
import TarjetaSeccion from '../componentes/comun/TarjetaSeccion.jsx'
import { useDatos } from '../hooks/useDatos.js'
import { useEmpresaActual } from '../hooks/useEmpresaActual.js'
import {
  cambiarActivo, cambiarClave, enlaceDelCatalogo, esOrigenLocal, estadoCatalogo,
} from '../servicios/catalogoPublico.js'
import { leerSesion } from '../servicios/sesion.js'
import '../estilos/catalogo-qr.css'

const TEXTO_CARTEL = 'Escanea y mira nuestros productos y precios'

/** Pantalla apagada: qué es y el botón para publicar. */
function Apagado({ enviando, alPublicar }) {
  return (
    <TarjetaSeccion
      titulo="Tu catálogo en un código QR"
      descripcion="Tus clientes lo escanean con el celular y ven tus productos y precios, sin iniciar sesión."
    >
      <ul className="catalogo-qr-lista">
        <li>No se muestran costos, existencias ni proveedores.</li>
        <li>Puedes dejar de publicar o cambiar el enlace cuando quieras.</li>
      </ul>
      <button type="button" className="boton" disabled={enviando} onClick={alPublicar}>
        {enviando ? 'Publicando…' : 'Publicar catálogo'}
      </button>
    </TarjetaSeccion>
  )
}

/** Pantalla encendida: el cartel (que es lo que se imprime), el enlace y sus acciones. */
function Encendido({ clave, nombre, enviando, alCambiar, alApagar }) {
  const enlace = enlaceDelCatalogo(clave)
  const [confirmando, setConfirmando] = useState(false)
  const [copiado, setCopiado] = useState(null)
  const botonCambiar = useRef(null)

  async function copiar() {
    try {
      await navigator.clipboard.writeText(enlace)
      setCopiado(true)
    } catch {
      setCopiado(false)
    }
  }

  return (
    <>
      <TarjetaSeccion titulo="Cartel para el mostrador" descripcion="Imprímelo y ponlo donde tus clientes lo vean.">
        <div className="catalogo-qr-cartel">
          <p className="catalogo-qr-cartel-nombre">{nombre}</p>
          <CodigoQr texto={enlace} tamano={280} />
          <p className="catalogo-qr-cartel-texto">{TEXTO_CARTEL}</p>
        </div>
        <div className="catalogo-qr-pantalla">
          {esOrigenLocal(window.location.origin) && (
            <Aviso tipo="aviso">
              Este enlace solo abre en este computador hasta que SGIP esté publicado en internet.
            </Aviso>
          )}
          <p className="catalogo-qr-etiqueta">Enlace del catálogo</p>
          <p className="catalogo-qr-enlace">{enlace}</p>
          <div className="catalogo-qr-acciones">
            <button type="button" className="boton" onClick={copiar}>
              Copiar enlace
            </button>
            <button type="button" className="boton secundario" disabled={!nombre} onClick={() => window.print()}>Imprimir cartel</button>
          </div>
          <p className="catalogo-qr-copiado" role="status">
            {copiado === true && 'Enlace copiado'}
            {copiado === false && 'No se pudo copiar: selecciona el enlace y cópialo a mano.'}
          </p>
        </div>
      </TarjetaSeccion>

      <div className="catalogo-qr-pantalla">
        <TarjetaSeccion titulo="Administrar" descripcion="Cambiar el enlace invalida el anterior: los carteles ya impresos dejan de servir.">
          {confirmando ? (
            <Confirmacion
              pregunta="¿Cambiar el enlace del catálogo?"
              detalle="El enlace y el código actuales dejarán de funcionar. Tendrás que imprimir el cartel de nuevo."
              textoConfirmar="Sí, cambiar el enlace" enviando={enviando}
              alConfirmar={async () => { if (await alCambiar()) { setConfirmando(false); setCopiado(null) } }}
              alCancelar={() => setConfirmando(false)}
              focoEstable={botonCambiar}
            />
          ) : (
            <div className="catalogo-qr-acciones">
              <button type="button" className="boton secundario" ref={botonCambiar} disabled={enviando} onClick={() => setConfirmando(true)}>
                Cambiar enlace
              </button>
              <button type="button" className="boton secundario" disabled={enviando} onClick={alApagar}>
                Dejar de publicar
              </button>
            </div>
          )}
        </TarjetaSeccion>
      </div>
    </>
  )
}

/**
 * «Catálogo QR»: el administrador publica su catálogo, ve el código, copia el enlace e imprime el cartel.
 * El plan lo cierra `App` (PlanNoIncluido); el servidor responde 403 si aun así se intenta encender.
 */
export default function CatalogoQr() {
  const { empresa } = useEmpresaActual(leerSesion()?.rol ?? null)
  const { datos, cargando, error, recargar } = useDatos(estadoCatalogo, [])
  const [nuevo, setNuevo] = useState(null)
  const [enviando, setEnviando] = useState(false)
  const [fallo, setFallo] = useState(null)
  const enCurso = useRef(false)

  const estado = nuevo ?? datos
  // Sin el nombre real (cargando o con error) no se imprime un cartel con un nombre inventado.
  const nombre = empresa?.nombreComercial?.trim() || empresa?.razonSocial?.trim() || ''

  /** Una acción a la vez: guarda el estado que devuelve el servidor o muestra su mensaje. */
  async function ejecutar(accion) {
    if (enCurso.current) return false
    enCurso.current = true
    setEnviando(true)
    setFallo(null)
    try {
      setNuevo(await accion())
      return true
    } catch (e) {
      setFallo(e.message || 'No se pudo completar la operación.')
      return false
    } finally {
      enCurso.current = false
      setEnviando(false)
    }
  }

  let cuerpo
  if (!estado && cargando) cuerpo = <EstadoCarga mensaje="Cargando tu catálogo…" />
  else if (!estado) cuerpo = <EstadoError error={error} alReintentar={recargar} />
  else if (estado.activo && estado.clave) {
    cuerpo = (
      <Encendido
        clave={estado.clave} nombre={nombre} enviando={enviando}
        alCambiar={() => ejecutar(cambiarClave)} alApagar={() => ejecutar(() => cambiarActivo(false))}
      />
    )
  } else cuerpo = <Apagado enviando={enviando} alPublicar={() => ejecutar(() => cambiarActivo(true))} />

  return (
    <div className="contenido catalogo-qr">
      <div className="catalogo-qr-pantalla">
        <EncabezadoPagina titulo="Catálogo QR" subtitulo="Comparte tus productos y precios con un código que se escanea." />
        {fallo && <Aviso tipo="peligro">{fallo}</Aviso>}
      </div>
      {cuerpo}
    </div>
  )
}
