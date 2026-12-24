import { useEffect, useId, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import Aviso from '../componentes/comun/Aviso.jsx'
import Campo from '../componentes/comun/Campo.jsx'
import MarcaSgip from '../componentes/comun/MarcaSgip.jsx'
import { api, ErrorApi } from '../servicios/api.js'
import { FORMA_DE_CORREO_DE_CUENTA } from '../servicios/correo.js'
import { borrarSesion, guardarSesion } from '../servicios/sesion.js'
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

/** El documento como lo guarda el servidor: sin los puntos ni los espacios con que se suele escribir. */
const sinSeparadores = (documento) => documento.replace(/[.\s]/g, '')

const largo = (texto, max, nombre) => (texto.length > max ? `${nombre} no puede pasar de ${max} caracteres.` : null)

/** Lo que se manda: los textos recortados, los opcionales en blanco como nulos y la contraseña sin tocar. */
function solicitud(d) {
  return {
    razonSocial: d.razonSocial.trim(),
    tipoDocumento: d.tipoDocumento,
    nit: sinSeparadores(d.nit),
    ciudad: d.ciudad.trim() || null,
    telefono: d.telefono.trim() || null,
    nombre: d.nombre.trim(),
    correo: d.correo.trim(),
    clave: d.clave,
    terminosVersion: TERMINOS.version,
  }
}

/** Por qué no se puede enviar lo escrito, campo por campo, con los mismos límites del servidor. */
function motivos(d) {
  const { razonSocial, nit, nombre, correo } = solicitud(d)
  return {
    razonSocial: razonSocial === '' ? 'Escribe el nombre del negocio.' : largo(razonSocial, 160, 'El nombre del negocio'),
    nit: nit === '' ? 'Escribe el número del documento.'
      : nit.includes('-') ? 'Escribe solo el número, sin el dígito de verificación.'
        : !/^\d{5,15}$/.test(nit) ? 'El número debe tener solo dígitos, entre 5 y 15.' : null,
    ciudad: largo(d.ciudad.trim(), 80, 'La ciudad'),
    telefono: largo(d.telefono.trim(), 20, 'El teléfono'),
    nombre: nombre === '' ? 'Escribe tu nombre.' : largo(nombre, 120, 'Tu nombre'),
    correo: correo === '' ? 'Escribe tu correo.'
      : !FORMA_DE_CORREO_DE_CUENTA.test(correo) ? 'Escribe un correo completo, como nombre@tienda.com.'
        : largo(correo, 120, 'El correo'),
    // Ocho espacios no son una contraseña: el servidor tampoco los acepta.
    clave: d.clave.trim() === '' ? 'Escribe una contraseña.'
      : d.clave.length < 8 ? 'La contraseña debe tener al menos 8 caracteres.' : largo(d.clave, 100, 'La contraseña'),
    repite: d.repite === '' ? 'Escribe otra vez la contraseña.'
      : d.repite !== d.clave ? 'Las contraseñas no coinciden.' : null,
    terminos: d.terminos ? null : 'Para crear tu cuenta tienes que aceptar los términos.',
  }
}

/**
 * Pantalla /registro: el dueño de un negocio crea su propia cuenta y queda dentro de su panel, con la prueba de
 * 30 días. Es pública; quien ya tiene sesión no llega aquí (`App.jsx` lo manda a su inicio).
 *
 * Sigue el patrón de `FormularioEmpresa`: valida todo antes de enviar, muestra cada motivo en su campo y lleva el
 * foco al primero. Un error, del tipo que sea, no borra lo escrito.
 */
export default function Registro() {
  useEffect(() => {
    document.title = 'Crea tu cuenta · SGIP'
    return () => { document.title = 'SGIP' }
  }, [])
  const navegar = useNavigate()
  const [datos, setDatos] = useState(VACIO)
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

  const fallos = motivos(datos)
  const ver = (campo) => conflictos[campo] ?? (intentos > 0 ? fallos[campo] : null)

  // Solo al enviar, no al limpiar un conflicto: si no, corregir un campo le quitaría el foco.
  useEffect(() => {
    if (intentos > 0) formulario.current?.querySelector('[aria-invalid="true"]')?.focus()
  }, [intentos])

  useEffect(() => {
    if (error) aviso.current?.focus()
  }, [error])

  const cambiar = (campo) => (e) => {
    const valor = e.target.type === 'checkbox' ? e.target.checked : e.target.value
    setDatos((d) => ({ ...d, [campo]: valor }))
    setConflictos((previos) => ({ ...previos, [campo]: undefined }))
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
      const sesion = await api.registrar(solicitud(datos))
      setDatos((d) => ({ ...d, clave: '', repite: '' }))
      // Sin intentos no hay motivos a la vista: si no, las claves recién vaciadas se reclamarían hasta cambiar de página.
      setIntentos(0)
      // Primero se olvida lo de quien usó antes el navegador (venta pendiente, logo, empresa): `guardarSesion` no
      // lo limpia. Y solo ahora, con la cuenta creada: un registro que falla no toca nada.
      borrarSesion()
      guardarSesion(sesion)
      navegar('/panel', { replace: true, state: { bienvenida: true } })
    } catch (err) {
      enCurso.current = false
      setEnviando(false)
      if (!(err instanceof ErrorApi)) {
        setError({ texto: 'No se pudo conectar con el servidor.' })
        return
      }
      const campo = CAMPO_POR_TIPO[err.tipo]
      if (campo) {
        setConflictos((previos) => ({ ...previos, [campo]: err.message }))
        setIntentos((n) => n + 1)
      } else {
        // `dato-repetido` es otro registro con el mismo correo o documento que terminó primero, quizá el propio. Un
        // 409 sin tipo es un interbloqueo o una espera agotada: no hay cuenta con la que entrar, solo reintentar.
        setError({ texto: err.message, entrar: err.tipo === DATO_REPETIDO })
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
            <Campo etiqueta="Correo" motivo={conflictos.correo ? <>{conflictos.correo} {entrar}</> : ver('correo')}>
              <input type="email" autoComplete="username" required {...control('correo')} />
            </Campo>
            <div className="acceso-fila">
              <Campo etiqueta="Contraseña" ayuda="Al menos 8 caracteres." motivo={ver('clave')}>
                <EntradaClave nombre="contraseña" reinicio={intentos} autoComplete="new-password" required {...control('clave')} />
              </Campo>
              <Campo etiqueta="Repite la contraseña" motivo={ver('repite')}>
                <EntradaClave nombre="contraseña repetida" reinicio={intentos} autoComplete="new-password" required {...control('repite')} />
              </Campo>
            </div>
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
