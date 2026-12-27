// Enrutador principal. Registra las pantallas públicas (landing, acceso, registro, términos, recuperar y cambiar clave) y,
// bajo el armazón con menú, una ruta por cada sección de `secciones.js`. Cada sección se
// carga bajo demanda (`lazy`) y se protege con `RutaDeSeccion` (comodidad; el backend decide).
import { lazy, Suspense, useEffect, useState } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import Armazon from './componentes/Armazon.jsx'
import ArribaAlNavegar from './componentes/ArribaAlNavegar.jsx'
import EstadoCarga from './componentes/comun/EstadoCarga.jsx'
import Acceso from './paginas/Acceso.jsx'
import Registro from './paginas/Registro.jsx'
import RecuperarClave from './paginas/RecuperarClave.jsx'
import CambiarClave from './paginas/CambiarClave.jsx'
import Catalogo from './paginas/Catalogo.jsx'
import Empresa from './paginas/Empresa.jsx'
import Importacion from './paginas/Importacion.jsx'
import Panel from './paginas/Panel.jsx'
import MiPlan from './paginas/MiPlan.jsx'
import PlanNoIncluido from './componentes/PlanNoIncluido.jsx'
import { useMiPlan } from './hooks/useMiPlan.js'
import { incluye } from './servicios/plan.js'
// La landing va en el paquete principal, no bajo demanda: cargada con `lazy`, Rolldown saca un trozo
// compartido y base.css/comun.css dejan de ser la primera hoja del build (scripts/comprobar-orden-estilos.js).
import Landing from './landing/Landing.jsx'
// La vitrina pública del catálogo QR también va en el paquete principal, por la misma razón que la landing.
import Vitrina from './paginas/publico/Vitrina.jsx'
import Terminos from './paginas/publico/Terminos.jsx'
import { puedeVer, seccionDe, seccionesDe } from './secciones.js'
import { borrarSesion, debeCambiarClave, haySesion, inicioSegunRol, leerSesion } from './servicios/sesion.js'

// Las secciones de la etapa 1 se cargan bajo demanda. Cada una es dueña de
// su carpeta y de sus subrutas: aquí solo se registra una vez.
// La landing también: quien entra con sesión nunca la ve, así que no tiene por qué descargarla.
const CatalogoQr = lazy(() => import('./paginas/CatalogoQr.jsx'))
const Informes = lazy(() => import('./paginas/informes/Informes.jsx'))
const Caja = lazy(() => import('./paginas/caja/Rutas.jsx'))
const Turnos = lazy(() => import('./paginas/caja/Turnos.jsx'))
const Clientes = lazy(() => import('./paginas/clientes/Clientes.jsx'))
const Domicilios = lazy(() => import('./paginas/caja/Domicilios.jsx'))
const Devolucion = lazy(() => import('./paginas/caja/Devolucion.jsx'))
const Cotizaciones = lazy(() => import('./paginas/cotizaciones/Rutas.jsx'))
const Encargos = lazy(() => import('./paginas/caja/Encargos.jsx'))
const MediosPago = lazy(() => import('./paginas/caja/MediosPago.jsx'))
const Usuarios = lazy(() => import('./paginas/usuarios/index.jsx'))
const Proveedores = lazy(() => import('./paginas/proveedores/index.jsx'))
const Compras = lazy(() => import('./paginas/compras/index.jsx'))
const Inventario = lazy(() => import('./paginas/inventario/index.jsx'))
const Precios = lazy(() => import('./paginas/precios/index.jsx'))
const Impuestos = lazy(() => import('./paginas/impuestos/index.jsx'))
const PlataformaEmpresas = lazy(() => import('./paginas/plataforma-empresas/index.jsx'))
const PlataformaTributario = lazy(() => import('./paginas/plataforma-tributario/index.jsx'))

/** Qué página atiende cada ruta de la tabla de secciones. */
const paginas = {
  '/caja': Caja,
  '/caja/domicilios': Domicilios,
  '/caja/devoluciones': Devolucion,
  '/cotizaciones': Cotizaciones,
  '/caja/encargos': Encargos,
  '/caja/turnos': Turnos,
  '/caja/medios-pago': MediosPago,
  '/panel': Panel,
  '/informes': Informes,
  '/catalogo': Catalogo,
  '/catalogo-qr': CatalogoQr,
  '/clientes': Clientes,
  '/importar': Importacion,
  '/proveedores': Proveedores,
  '/compras': Compras,
  '/inventario': Inventario,
  '/precios': Precios,
  '/impuestos': Impuestos,
  '/usuarios': Usuarios,
  '/mi-plan': MiPlan,
  '/empresa': Empresa,
  '/plataforma/empresas': PlataformaEmpresas,
  '/plataforma/tributario': PlataformaTributario,
}

/** A dónde mandar a quien aún no puede ver una pantalla con sesión, o null si puede. */
function desvioDeSesion() {
  if (!haySesion()) return '/acceso'
  // Quien aún tiene la contraseña inicial no ve ninguna otra pantalla:
  // el backend le responde 403 a todo lo demás, y esto le ahorra el muro.
  if (debeCambiarClave()) return '/cambiar-clave'
  return null
}

/** Un rol que la tabla no conoce no tiene dónde empezar. */
function sinDondeEmpezar(sesion) {
  return Boolean(sesion) && !sesion.debeCambiarClave && seccionesDe(sesion.rol).length === 0
}

/**
 * Dónde empieza quien tiene sesión. Un rol que la tabla no conoce no tiene
 * dónde empezar: llevarlo a un inicio que tampoco puede ver sería un bucle
 * de redirecciones, así que va al acceso (y `IrAlInicio` le cierra la sesión).
 * No escribe nada: se llama al pintar.
 */
function inicioDeSesion() {
  if (!haySesion()) return '/acceso'
  const sesion = leerSesion()
  if (sesion.debeCambiarClave) return '/cambiar-clave'
  if (sinDondeEmpezar(sesion)) return '/acceso'
  return inicioSegunRol(sesion)
}

/** Redirige al inicio de la sesión; la sesión de un rol sin inicio se cierra en un efecto, no al pintar. */
function IrAlInicio() {
  const cerrar = sinDondeEmpezar(leerSesion())
  useEffect(() => { if (cerrar) borrarSesion() }, [cerrar])
  return <Navigate to={inicioDeSesion()} replace />
}

/**
 * Esta guarda es comodidad, no seguridad: evita mostrar una pantalla a
 * quien no debe verla. Quien decide de verdad es el backend, que responde
 * 401 o 403. Un front nunca protege datos; solo evita pedirlos en vano.
 *
 * Los permisos salen de la tabla de secciones, la misma del menú.
 */
function RutaDeSeccion({ ruta, children }) {
  const desvio = desvioDeSesion()
  if (desvio) return <Navigate to={desvio} replace />
  if (!puedeVer(ruta, leerSesion()?.rol)) return <IrAlInicio />
  return children
}

// Secciones que, sin la función en el plan, se reemplazan por la pantalla «Disponible en el plan X».
// Las demás (domicilios, encargos, compras) siguen visibles: ahí solo se avisa que no se puede crear.
const CERRADAS_POR_PLAN = new Set(['/importar', '/informes', '/catalogo-qr'])

/** Muestra la pantalla de plan no incluido si la sección lo exige y el plan no la trae; si no, la página. */
function SegunPlan({ ruta, children }) {
  const miPlan = useMiPlan()
  const funcion = seccionDe(ruta)?.funcion
  if (CERRADAS_POR_PLAN.has(ruta) && funcion && !incluye(miPlan, funcion)) {
    return <PlanNoIncluido funcion={funcion} rol={leerSesion()?.rol} />
  }
  return children
}

/** El armazón solo se pinta con sesión válida: sin ella, ni menú ni parpadeo. */
function ArmazonConSesion() {
  const desvio = desvioDeSesion()
  return desvio ? <Navigate to={desvio} replace /> : <Armazon />
}

/** La pantalla de cambiar la contraseña: exige sesión, pero no la bloquea. */
function SoloConSesion({ children }) {
  return haySesion() ? children : <Navigate to="/acceso" replace />
}

/** La dirección principal: la landing para quien llega sin sesión; con sesión, su inicio de siempre. */
function Principal() {
  return haySesion() ? <IrAlInicio /> : <Landing />
}

/**
 * El registro, para quien llega sin sesión; con sesión, su inicio. Se decide una sola vez, al llegar: si se mirara en
 * cada pintada, la sesión que guarda el propio registro lo desviaría al panel antes de tiempo y sin la bienvenida.
 */
function RegistroSinSesion() {
  const [conSesion] = useState(haySesion)
  return conSesion ? <IrAlInicio /> : <Registro />
}

/** Árbol de rutas: públicas, de cambio de clave y las secciones protegidas dentro del armazón. */
export default function App() {
  return (
    <>
      <ArribaAlNavegar />
      <Routes>
        <Route path="/" element={<Principal />} />
        {/* Entrada de la app instalada (start_url del manifiesto). El comodín ya la cubre; queda explícita para que no se pierda. */}
        <Route path="/app" element={<IrAlInicio />} />
        <Route path="/acceso" element={<Acceso />} />
        <Route path="/registro" element={<RegistroSinSesion />} />
        <Route path="/recuperar-clave" element={<RecuperarClave />} />
        <Route path="/terminos" element={<Terminos />} />
        <Route path="/c/:clave" element={<Vitrina />} />
        <Route path="/cambiar-clave" element={<SoloConSesion><CambiarClave /></SoloConSesion>} />
        <Route element={<ArmazonConSesion />}>
          {/* Una ruta por sección de la tabla `paginas`; `/*` deja que cada sección maneje sus subrutas. */}
          {Object.entries(paginas).map(([ruta, Pagina]) => (
            <Route
              key={ruta}
              path={`${ruta}/*`}
              element={(
                <RutaDeSeccion ruta={ruta}>
                  <SegunPlan ruta={ruta}><Suspense fallback={<EstadoCarga />}><Pagina /></Suspense></SegunPlan>
                </RutaDeSeccion>
              )}
            />
          ))}
        </Route>
        {/* Cualquier ruta desconocida lleva al inicio que corresponde a la sesión. */}
        <Route path="*" element={<IrAlInicio />} />
      </Routes>
    </>
  )
}
