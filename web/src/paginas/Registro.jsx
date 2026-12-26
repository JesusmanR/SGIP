import { useEffect, useId, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import Aviso from '../componentes/comun/Aviso.jsx'
import BotonGoogle from '../componentes/comun/BotonGoogle.jsx'
import Campo from '../componentes/comun/Campo.jsx'
import MarcaSgip from '../componentes/comun/MarcaSgip.jsx'
import { api, ErrorApi } from '../servicios/api.js'
import { FORMA_DE_CORREO_DE_CUENTA } from '../servicios/correo.js'
import { correoDeSinCuenta, GOOGLE_SIN_CONFIRMAR } from '../servicios/google.js'
import { borrarSesion, guardarSesion, inicioSegunRol } from '../servicios/sesion.js'
import EntradaClave from './acceso/EntradaClave.jsx'
import PanelDeMarca from './acceso/PanelDeMarca.jsx'
import { TERMINOS } from './publico/terminos.js'
import '../estilos/acceso.css'

const VACIO = {
  razonSocial: '', tipoDocumento: 'NIT', nit: '', ciudad: '', telefono: '',
  nombre: '', correo: '', clave: '', repite: '', terminos: false,
}

// Errores del servidor que corresponden a un campo (por su `type` de ProblemDetail). Los demás salen en el aviso de arriba.
const CAMPO_POR_TIPO = {
  'urn:sgip:nit-repetido': 'nit',
  'urn:sgip:empresa:documento-invalido': 'nit',
  'urn:sgip:correo-repetido': 'correo',
}

/** El 409 de un dato repetido que solo vio la base: el único, además del correo repetido, que ofrece entrar. */
const DATO_REPETIDO = 'urn:sgip:dato-repetido'

/** El 409 de Google cuando ese correo ya entra con contraseña: también ofrece ir a iniciar sesión. */
const CUENTA_CON_CLAVE = 'CUENTA_CON_CLAVE'

/** El documento como lo guarda el servidor: sin los puntos ni los espacios con que se suele escribir. */
const sinSeparadores = (documento) => documento.replace(/[.\s]/g, '')

const largo = (texto, max, nombre) => (texto.length > max ? `${nombre} no puede pasar de ${max} caracteres.` : null)

/** Lo común a los dos registros: los textos recortados y los opcionales en blanco como nulos. */
function datosDelNegocio(d) {
  return {
    razonSocial: d.razonSocial.trim(),
    tipoDocumento: d.tipoDocumento,
    nit: sinSeparadores(d.nit),
    ciudad: d.ciudad.trim() || null,
    telefono: d.telefono.trim() || null,
    nombre: d.nombre.trim(),
  }
}

/** Lo que se manda en el registro de siempre: el negocio, el correo y la contraseña sin tocar. */
function solicitud(d) {
  return { ...datosDelNegocio(d), correo: d.correo.trim(), clave: d.clave, terminosVersion: TERMINOS.version }
}

/** Lo que se manda con Google: el negocio y la credencial; el correo lo toma el servidor de ella y no hay clave. */
function solicitudConGoogle(d, google) {
  return { credencial: google.credencial, ...datosDelNegocio(d), terminosVersion: TERMINOS.version }
}

/**
 * El `state.google` que deja el acceso cuando la cuenta de Google aún no tiene negocio, o null si no sirve.
 * Sin credencial o sin correo no hay modo Google.
 */
function googleDeLaNavegacion(estado) {
  const google = estado?.google
  if (typeof google?.credencial !== 'string' || google.credencial === '') return null
  if (typeof google.correo !== 'string' || google.correo === '') return null
  return { credencial: google.credencial, correo: google.correo, nombre: typeof google.nombre === 'string' ? google.nombre : '' }
}

/** Los datos al entrar al modo Google: el nombre de Google solo si el campo estaba vacío. */
const conNombreDeGoogle = (d, google) => (d.nombre.trim() === '' && google.nombre ? { ...d, nombre: google.nombre } : d)

/** Por qué no se puede enviar lo escrito, campo por campo, con los mismos límites del servidor. */
function motivos(d, google) {
  const { razonSocial, nit, nombre, correo } = solicitud(d)
  const comunes = {
    razonSocial: razonSocial === '' ? 'Escribe el nombre del negocio.' : largo(razonSocial, 160, 'El nombre del negocio'),
    nit: nit === '' ? 'Escribe el número del documento.'
      : nit.includes('-') ? 'Escribe solo el número, sin el dígito de verificación.'
        : !/^\d{5,15}$/.test(nit) ? 'El número debe tener solo dígitos, entre 5 y 15.' : null,
    ciudad: largo(d.ciudad.trim(), 80, 'La ciudad'),
    telefono: largo(d.telefono.trim(), 20, 'El teléfono'),
    nombre: nombre === '' ? 'Escribe tu nombre.' : largo(nombre, 120, 'Tu nombre'),
    terminos: d.terminos ? null : 'Para crear tu cuenta tienes que aceptar los términos.',
  }
  // Con Google no hay correo que escribir ni contraseña: no se reclaman.
  if (google) return comunes
  return {
    ...comunes,
    correo: correo === '' ? 'Escribe tu correo.'
      : !FORMA_DE_CORREO_DE_CUENTA.test(correo) ? 'Escribe un correo completo, como nombre@tienda.com.'
        : largo(correo, 120, 'El correo'),
    // Ocho espacios no son una contraseña: el servidor tampoco los acepta.
    clave: d.clave.trim() === '' ? 'Escribe una contraseña.'
      : d.clave.length < 8 ? 'La contraseña debe tener al menos 8 caracteres.' : largo(d.clave, 100, 'La contraseña'),
    repite: d.repite === '' ? 'Escribe otra vez la contraseña.'
      : d.repite !== d.clave ? 'Las contraseñas no coinciden.' : null,
  }
}

/** Los conflictos sin los de campos que el modo Google no muestra: uno escondido bloquearía el envío sin decirlo. */
function sinConflictosDeCuenta(conflictos) {
  const resto = { ...conflictos }
  for (const campo of ['correo', 'clave', 'repite']) delete resto[campo]
  return resto
}

/**
 * Pantalla /registro: el dueño de un negocio crea su propia cuenta y queda dentro de su panel, con la prueba de
 * 30 días. Es pública; quien ya tiene sesión no llega aquí (`App.jsx` lo manda a su inicio).
 *
 * Sigue el patrón de `FormularioEmpresa`: valida todo antes de enviar, muestra cada motivo en su campo y lleva el
 * foco al primero. Un error, del tipo que sea, no borra lo escrito.
 *
 * Con Google (ADR-0041) hay un modo propio: el correo es el de la cuenta de Google, fijo, y no hay contraseña. Se
 * entra con el botón de arriba (si la cuenta aún no tiene negocio) o llegando del acceso con `state.google`.
 */
export default function Registro() {
  useEffect(() => {
    document.title = 'Crea tu cuenta · SGIP'
    return () => { document.title = 'SGIP' }
  }, [])
  const navegar = useNavigate()
  const location = useLocation()
  // La cuenta de Google elegida (`{ credencial, correo, nombre }`), o null fuera del modo Google.
  const [google, setGoogle] = useState(() => googleDeLaNavegacion(location.state))
  const [datos, setDatos] = useState(() => (google ? conNombreDeGoogle(VACIO, google) : VACIO))
  const [intentos, setIntentos] = useState(0)
  const [enviando, setEnviando] = useState(false)
  // El aviso de arriba: `{ texto, entrar }`; `entrar` ofrece ir a iniciar sesión.
  const [error, setError] = useState(null)
  // Lo que el servidor rechazó de un campo; se quita al editarlo.
  const [conflictos, setConflictos] = useState({})
  const formulario = useRef(null)
  const aviso = useRef(null)
  const enCurso = useRef(false)
  const idTerminos = useId()
  // Al cambiar de modo, lo enfocado desaparece: el foco va a lo que aparece en su lugar (`'cuenta'` o `'correo'`).
  const filaCuenta = useRef(null)
  const campoCorreo = useRef(null)
  const focoTrasCambio = useRef(null)

  // `state.google` se lee una vez y se limpia: al recargar, la credencial ya no estaría vigente.
  const limpiado = useRef(false)
  useEffect(() => {
    if (limpiado.current || !location.state?.google) return
    limpiado.current = true
    navegar(location.pathname, { replace: true, state: null })
  }, [location.state, location.pathname, navegar])

  const fallos = motivos(datos, google)
  const ver = (campo) => conflictos[campo] ?? (intentos > 0 ? fallos[campo] : null)

  // Solo al enviar, no al limpiar un conflicto: si no, corregir un campo le quitaría el foco.
  useEffect(() => {
    if (intentos > 0) formulario.current?.querySelector('[aria-invalid="true"]')?.focus()
  }, [intentos])

  useEffect(() => {
    if (error) aviso.current?.focus()
  }, [error])

  // Solo cuando lo pidió quien cambió de modo: tras un 401 el foco es del aviso, y al llegar del acceso, de nadie.
  useEffect(() => {
    const destino = focoTrasCambio.current
    focoTrasCambio.current = null
    if (destino === 'cuenta') filaCuenta.current?.focus()
    else if (destino === 'correo') campoCorreo.current?.focus()
  }, [google])

  const cambiar = (campo) => (e) => {
    const valor = e.target.type === 'checkbox' ? e.target.checked : e.target.value
    setDatos((d) => ({ ...d, [campo]: valor }))
    setConflictos((previos) => ({ ...previos, [campo]: undefined }))
  }

  /**
   * Cambia la sesión del navegador por la nueva y va a `destino`. Primero se olvida lo de quien usó antes el
   * navegador (venta pendiente, logo, empresa): `guardarSesion` no lo limpia. Y solo ahora, con la cuenta lista:
   * un intento que falla no toca nada.
   */
  function entrarCon(sesion, destino, estado) {
    borrarSesion()
    guardarSesion(sesion)
    navegar(destino, { replace: true, state: estado })
  }

  /**
   * Entra al modo Google: sin los motivos ni los conflictos de los campos que se esconden. El foco va a la fila de la
   * cuenta, que ocupa el sitio del botón: el lector anuncia qué cuenta quedó elegida.
   */
  function usarGoogle(cuenta) {
    focoTrasCambio.current = 'cuenta'
    setGoogle(cuenta)
    setDatos((d) => conNombreDeGoogle(d, cuenta))
    setConflictos(sinConflictosDeCuenta)
    setIntentos(0)
  }

  /** «Usar otro correo»: sale del modo Google y el foco va al campo del correo, que aparece en lugar de la fila. */
  function usarOtroCorreo() {
    focoTrasCambio.current = 'correo'
    // El aviso era de la cuenta que se deja. No va en `dejarGoogle`: el 401 sale del modo y pone el suyo.
    setError(null)
    dejarGoogle()
  }

  /** Sale del modo Google: vuelven el correo y las contraseñas, vacíos y sin marcas rojas. */
  function dejarGoogle() {
    setGoogle(null)
    setDatos((d) => ({ ...d, correo: '', clave: '', repite: '' }))
    setIntentos(0)
  }

  /**
   * Lo que llega del botón de Google. Si esa cuenta ya tiene su negocio, entra a su inicio (sin la bienvenida, que
   * es de quien acaba de crear la cuenta); si no, pasa al modo Google con lo que confirmó el servidor.
   */
  async function conGoogle(credencial) {
    if (enCurso.current) return
    enCurso.current = true
    setEnviando(true)
    setError(null)
    try {
      const sesion = await api.entrarConGoogle(credencial)
      entrarCon(sesion, inicioSegunRol(sesion), null)
    } catch (err) {
      soltar()
      if (!(err instanceof ErrorApi)) {
        setError({ texto: 'No se pudo conectar con el servidor.' })
      } else if (err.codigo !== 'SIN_CUENTA') {
        setError({ texto: err.message, entrar: err.codigo === CUENTA_CON_CLAVE })
      } else {
        const correo = correoDeSinCuenta(err)
        // Sin el correo no hay qué mostrar como cuenta elegida: mejor volver a elegirla que un modo a medias.
        if (correo) usarGoogle({ credencial, correo, nombre: err.cuerpo?.nombre ?? '' })
        else setError({ texto: GOOGLE_SIN_CONFIRMAR })
      }
    }
  }

  /**
   * El 409 CUENTA_CON_CLAVE de `/registro/google` también sale cuando el alta sí se hizo y se perdió la respuesta:
   * se intenta entrar una vez con la misma credencial. Devuelve si entró; si no, quien llama muestra el aviso del 409.
   */
  async function reintentarEntrada() {
    try {
      const sesion = await api.entrarConGoogle(google.credencial)
      entrarCon(sesion, inicioSegunRol(sesion), null)
      return true
    } catch {
      return false
    }
  }

  /** Deja volver a enviar. */
  function soltar() {
    enCurso.current = false
    setEnviando(false)
  }

  /** Crea la cuenta y entra: valida, envía, cambia la sesión del navegador por la nueva y va al panel. */
  async function enviar(e) {
    e.preventDefault()
    if (enCurso.current) return
    setIntentos((n) => n + 1)
    setError(null)
    if ([...Object.values(fallos), ...Object.values(conflictos)].some(Boolean)) return

    // El estado `enviando` llega con la siguiente pintada; esta marca frena un segundo clic en el mismo instante.
    enCurso.current = true
    setEnviando(true)
    try {
      const sesion = google ? await api.registrarConGoogle(solicitudConGoogle(datos, google)) : await api.registrar(solicitud(datos))
      setDatos((d) => ({ ...d, clave: '', repite: '' }))
      // Sin intentos no hay motivos a la vista: si no, las claves recién vaciadas se reclamarían hasta cambiar de página.
      setIntentos(0)
      entrarCon(sesion, '/panel', { bienvenida: true })
    } catch (err) {
      if (google && err instanceof ErrorApi && err.codigo === CUENTA_CON_CLAVE) {
        if (await reintentarEntrada()) return
        soltar()
        setError({ texto: err.message, entrar: true })
        return
      }
      soltar()
      if (!(err instanceof ErrorApi)) {
        setError({ texto: 'No se pudo conectar con el servidor.' })
        return
      }
      if (google && err.estado === 401) {
        // La credencial dura cerca de una hora: hay que volver a elegir la cuenta.
        dejarGoogle()
        setError({ texto: 'Vuelve a elegir tu cuenta de Google' })
        return
      }
      const campo = CAMPO_POR_TIPO[err.tipo]
      // En modo Google el correo no está a la vista: su error va arriba, como cualquier otro sin campo.
      if (campo && !(google && campo === 'correo')) {
        setConflictos((previos) => ({ ...previos, [campo]: err.message }))
        setIntentos((n) => n + 1)
      } else {
        // `dato-repetido` es otro registro con el mismo correo o documento que terminó primero, quizá el propio. Un
        // 409 sin tipo es un interbloqueo o una espera agotada: no hay cuenta con la que entrar, solo reintentar.
        setError({ texto: err.message, entrar: err.tipo === DATO_REPETIDO || err.tipo === 'urn:sgip:correo-repetido' })
      }
    }
  }

  const control = (campo) => ({ value: datos[campo], onChange: cambiar(campo) })
  const entrar = <Link to="/acceso">Iniciar sesión</Link>
  const motivoTerminos = ver('terminos')

  return (
    <main className="acceso acceso--ingreso acceso--registro">
      {/* Antes que el formulario: se ve a la izquierda y su marca es un enlace, así el teclado sigue ese orden. */}
      <PanelDeMarca />

      <section className="acceso-formulario">
        <MarcaSgip variante="acceso" />
        <form onSubmit={enviar} noValidate ref={formulario}>
          <h1>Crea tu cuenta gratis</h1>
          <p className="sub">30 días con todo incluido. Sin tarjeta.</p>

          {/* Ya elegida la cuenta, el botón sobra: la fila de la cuenta de Google ocupa su lugar, a la vista. */}
          {google ? (
            <div
              className="acceso-cuenta acceso-cuenta--correo"
              role="group"
              aria-label={`Tu cuenta de Google: ${google.correo}`}
              tabIndex={-1}
              ref={filaCuenta}
            >
              <span className="acceso-nombre">{`Tu cuenta de Google: ${google.correo}`}</span>
              <button type="button" className="enlace acceso-cambiar" onClick={usarOtroCorreo}>Usar otro correo</button>
            </div>
          ) : (
            <BotonGoogle accion="registro" divisor="abajo" alRecibir={conGoogle} />
          )}

          {error && (
            <div tabIndex={-1} ref={aviso} className="aviso-foco">
              <Aviso tipo="peligro">{error.texto}{error.entrar && <> {entrar}</>}</Aviso>
            </div>
          )}

          <fieldset className="acceso-grupo">
            <legend>Tu negocio</legend>
            <Campo etiqueta="Nombre del negocio" motivo={ver('razonSocial')}>
              <input type="text" autoComplete="organization" required {...control('razonSocial')} />
            </Campo>
            <div className="acceso-fila">
              <Campo etiqueta="Documento">
                <select {...control('tipoDocumento')}>
                  <option value="NIT">NIT</option>
                  <option value="CC">CC (cédula)</option>
                </select>
              </Campo>
              <Campo etiqueta="Número" ayuda="Sin dígito de verificación." motivo={ver('nit')}>
                <input type="text" inputMode="numeric" autoComplete="off" required {...control('nit')} />
              </Campo>
            </div>
            <div className="acceso-fila">
              <Campo etiqueta="Ciudad (opcional)" motivo={ver('ciudad')}>
                <input type="text" autoComplete="address-level2" {...control('ciudad')} />
              </Campo>
              <Campo etiqueta="Teléfono (opcional)" motivo={ver('telefono')}>
                <input type="tel" autoComplete="tel" {...control('telefono')} />
              </Campo>
            </div>
          </fieldset>

          <fieldset className="acceso-grupo">
            <legend>Tu cuenta de administrador</legend>
            <Campo etiqueta="Tu nombre" motivo={ver('nombre')}>
              <input type="text" autoComplete="name" required {...control('nombre')} />
            </Campo>
            {!google && (
              <>
                <Campo etiqueta="Correo" motivo={conflictos.correo ? <>{conflictos.correo} {entrar}</> : ver('correo')}>
                  <input type="email" autoComplete="username" required ref={campoCorreo} {...control('correo')} />
                </Campo>
                <div className="acceso-fila">
                  <Campo etiqueta="Contraseña" ayuda="Al menos 8 caracteres." motivo={ver('clave')}>
                    <EntradaClave nombre="contraseña" reinicio={intentos} autoComplete="new-password" required {...control('clave')} />
                  </Campo>
                  <Campo etiqueta="Repite la contraseña" motivo={ver('repite')}>
                    <EntradaClave nombre="contraseña repetida" reinicio={intentos} autoComplete="new-password" required {...control('repite')} />
                  </Campo>
                </div>
              </>
            )}
          </fieldset>

          <div className="acceso-terminos">
            <label className="casilla">
              <input
                type="checkbox"
                checked={datos.terminos}
                onChange={cambiar('terminos')}
                required
                aria-invalid={motivoTerminos ? 'true' : undefined}
                aria-describedby={motivoTerminos ? idTerminos : undefined}
              />
              <span>
                Acepto los{' '}
                <Link to="/terminos" target="_blank" rel="noopener noreferrer">
                  términos de uso y la política de datos{' '}
                  <span className="solo-lector">(se abre en otra pestaña)</span>
                </Link>
              </span>
            </label>
            <small id={idTerminos} role="status" className="campo-mensaje error">{motivoTerminos}</small>
          </div>

          <button className="boton" type="submit" disabled={enviando}>
            {enviando ? 'Creando tu cuenta…' : 'Crear mi cuenta'}
          </button>
          <p className="acceso-pie">¿Ya tienes cuenta? <Link className="enlace" to="/acceso">Inicia sesión</Link></p>
        </form>
      </section>
    </main>
  )
}
