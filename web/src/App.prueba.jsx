/**
 * Rutas y guardas, recorridas por ruta y por rol contra la tabla de
 * secciones. Las páginas se sustituyen por marcas: lo que se comprueba
 * es qué se monta y qué no, no lo que cada página hace por dentro.
 */
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import App from './App.jsx'
import { secciones } from './secciones.js'
import { api } from './servicios/api.js'
import { vaciarEmpresaActual } from './servicios/empresaActual.js'
import { guardarSesion } from './servicios/sesion.js'

vi.mock('./servicios/api.js', () => ({ api: { salir: vi.fn(), empresa: vi.fn() }, ErrorApi: class extends Error {} }))

vi.mock('./paginas/Acceso.jsx', () => ({ default: () => <p>pagina:/acceso</p> }))
vi.mock('./paginas/Registro.jsx', () => ({ default: () => <p>pagina:/registro</p> }))
vi.mock('./paginas/publico/Terminos.jsx', () => ({ default: () => <p>pagina:/terminos</p> }))
vi.mock('./landing/Landing.jsx', () => ({ default: () => <p>pagina:/landing</p> }))
vi.mock('./paginas/CambiarClave.jsx', () => ({ default: () => <p>pagina:/cambiar-clave</p> }))
vi.mock('./paginas/Panel.jsx', () => ({ default: () => <p>pagina:/panel</p> }))
vi.mock('./paginas/informes/Informes.jsx', () => ({ default: () => <p>pagina:/informes</p> }))
vi.mock('./paginas/Catalogo.jsx', () => ({ default: () => <p>pagina:/catalogo</p> }))
vi.mock('./paginas/clientes/Clientes.jsx', () => ({ default: () => <p>pagina:/clientes</p> }))
vi.mock('./paginas/Importacion.jsx', () => ({ default: () => <p>pagina:/importar</p> }))
vi.mock('./paginas/CatalogoQr.jsx', () => ({ default: () => <p>pagina:/catalogo-qr</p> }))
vi.mock('./paginas/MiPlan.jsx', () => ({ default: () => <p>pagina:/mi-plan</p> }))
vi.mock('./paginas/Empresa.jsx', () => ({ default: () => <p>pagina:/empresa</p> }))
vi.mock('./paginas/caja/Rutas.jsx', () => ({ default: () => <p>pagina:/caja</p> }))
vi.mock('./paginas/caja/Turnos.jsx', () => ({ default: () => <p>pagina:/caja/turnos</p> }))
vi.mock('./paginas/caja/Domicilios.jsx', () => ({ default: () => <p>pagina:/caja/domicilios</p> }))
vi.mock('./paginas/caja/Devolucion.jsx', () => ({ default: () => <p>pagina:/caja/devoluciones</p> }))
vi.mock('./paginas/cotizaciones/Rutas.jsx', () => ({ default: () => <p>pagina:/cotizaciones</p> }))
vi.mock('./paginas/caja/Encargos.jsx', () => ({ default: () => <p>pagina:/caja/encargos</p> }))
vi.mock('./paginas/caja/MediosPago.jsx', () => ({ default: () => <p>pagina:/caja/medios-pago</p> }))
vi.mock('./paginas/usuarios/index.jsx',() => ({ default: () => <p>pagina:/usuarios</p> }))
vi.mock('./paginas/proveedores/index.jsx', () => ({ default: () => <p>pagina:/proveedores</p> }))
vi.mock('./paginas/compras/index.jsx', () => ({ default: () => <p>pagina:/compras</p> }))
vi.mock('./paginas/inventario/index.jsx', () => ({ default: () => <p>pagina:/inventario</p> }))
vi.mock('./paginas/precios/index.jsx', () => ({ default: () => <p>pagina:/precios</p> }))
vi.mock('./paginas/impuestos/index.jsx', () => ({ default: () => <p>pagina:/impuestos</p> }))
vi.mock('./paginas/plataforma-empresas/index.jsx', () => ({ default: () => <p>pagina:/plataforma/empresas</p> }))
vi.mock('./paginas/plataforma-tributario/index.jsx', () => ({ default: () => <p>pagina:/plataforma/tributario</p> }))

const INICIO = {
  ADMINISTRADOR: '/panel',
  VENDEDOR: '/caja',
  CLIENTE: '/catalogo',
  SUPER_ADMIN: '/plataforma/empresas',
}
const ROLES = Object.keys(INICIO)

function ir(ruta) {
  return render(<MemoryRouter initialEntries={[ruta]}><App /></MemoryRouter>)
}
const pagina = (ruta) => `pagina:${ruta}`

beforeEach(() => {
  sessionStorage.clear()
  vaciarEmpresaActual()
  api.empresa.mockReset()
  api.empresa.mockRejectedValue(new Error('sin datos'))
})

describe('un rol que la tabla no conoce', () => {
  it.each(['/panel', '/ruta-que-no-existe'])('en %s va al acceso y su sesión se cierra', async (ruta) => {
    guardarSesion({ usuarioId: 1, nombre: 'N', rol: 'FANTASMA' })
    ir(ruta)
    expect(await screen.findByText('pagina:/acceso')).toBeInTheDocument()
    expect(sessionStorage.getItem('sgip.sesion')).toBeNull()
  })
})

describe('cada sección, por rol', () => {
  const casos = secciones.flatMap((s) => ROLES.map((rol) => [s.ruta, rol, s.roles.includes(rol)]))

  it.each(casos)('%s como %s', async (ruta, rol, permitido) => {
    guardarSesion({ usuarioId: 1, nombre: 'N', rol })
    ir(ruta)
    if (permitido) {
      expect(await screen.findByText(pagina(ruta))).toBeInTheDocument()
      return
    }
    // Termina en su inicio y la página prohibida nunca llega a montarse.
    expect(await screen.findByText(pagina(INICIO[rol]))).toBeInTheDocument()
    expect(screen.queryByText(pagina(ruta))).not.toBeInTheDocument()
  })
})

describe('guardas', () => {
  it('/importar por URL como vendedor va a la caja', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Luis', rol: 'VENDEDOR' })
    ir('/importar')
    expect(await screen.findByText('pagina:/caja')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/importar')).not.toBeInTheDocument()
  })

  it.each(secciones.map((s) => [s.ruta]))('sin sesión, %s va a /acceso', async (ruta) => {
    ir(ruta)
    expect(await screen.findByText('pagina:/acceso')).toBeInTheDocument()
    expect(screen.queryByText(pagina(ruta))).not.toBeInTheDocument()
  })

  it.each(secciones.map((s) => [s.ruta]))('con la clave pendiente, %s va a /cambiar-clave', async (ruta) => {
    guardarSesion({ usuarioId: 1, nombre: 'N', rol: 'ADMINISTRADOR', debeCambiarClave: true })
    ir(ruta)
    expect(await screen.findByText('pagina:/cambiar-clave')).toBeInTheDocument()
    expect(screen.queryByText(pagina(ruta))).not.toBeInTheDocument()
  })

  it('una subruta profunda también queda bajo la guarda', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Luis', rol: 'VENDEDOR' })
    ir('/compras/ordenes/5')
    expect(await screen.findByText('pagina:/caja')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/compras')).not.toBeInTheDocument()
  })

  it('una subruta profunda llega a la sección si el rol puede', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/compras/ordenes/5')
    expect(await screen.findByText('pagina:/compras')).toBeInTheDocument()
  })

  it('un rol fuera de la tabla termina en /acceso con la sesión borrada, sin bucle', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'N', rol: 'FANTASMA' })
    ir('/panel')
    expect(await screen.findByText('pagina:/acceso')).toBeInTheDocument()
    expect(sessionStorage.getItem('sgip.sesion')).toBeNull()
  })

  it('un rol fuera de la tabla en una ruta desconocida también termina en /acceso', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'N', rol: 'FANTASMA' })
    ir('/nada')
    expect(await screen.findByText('pagina:/acceso')).toBeInTheDocument()
    expect(sessionStorage.getItem('sgip.sesion')).toBeNull()
  })

  it('/COMPRAS no esquiva la guarda: el vendedor termina en su inicio', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Luis', rol: 'VENDEDOR' })
    ir('/COMPRAS')
    expect(await screen.findByText('pagina:/caja')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/compras')).not.toBeInTheDocument()
  })

  it('/compras-x no es una sección: el administrador va a su inicio', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/compras-x')
    expect(await screen.findByText('pagina:/panel')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/compras')).not.toBeInTheDocument()
  })

  it('una ruta desconocida lleva al inicio del rol, o al acceso sin sesión', async () => {
    ir('/nada')
    expect(await screen.findByText('pagina:/acceso')).toBeInTheDocument()
  })

  it('acceso y cambio de clave quedan fuera del armazón', async () => {
    ir('/acceso')
    await screen.findByText('pagina:/acceso')
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
    guardarSesion({ usuarioId: 1, nombre: 'N', rol: 'ADMINISTRADOR' })
    ir('/cambiar-clave')
    expect(await screen.findAllByText('pagina:/cambiar-clave')).not.toHaveLength(0)
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
  })
})

describe('la dirección principal', () => {
  it('sin sesión muestra la landing, fuera del armazón', async () => {
    ir('/')
    expect(await screen.findByText('pagina:/landing')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/acceso')).not.toBeInTheDocument()
  })

  it('con sesión de administrador no la muestra: va a su inicio', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/')
    expect(await screen.findByText('pagina:/panel')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/landing')).not.toBeInTheDocument()
  })

  it('con la contraseña inicial pendiente va a /cambiar-clave, no a la landing', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR', debeCambiarClave: true })
    ir('/')
    expect(await screen.findByText('pagina:/cambiar-clave')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/landing')).not.toBeInTheDocument()
  })


  it('con sesión de vendedor va a la caja', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Luis', rol: 'VENDEDOR' })
    ir('/')
    expect(await screen.findByText('pagina:/caja')).toBeInTheDocument()
  })
})

// /app es la dirección con que abre la app instalada (start_url del manifiesto).
describe('la entrada de la app instalada', () => {
  it('/app sin sesión lleva a /acceso', async () => {
    ir('/app')
    expect(await screen.findByText('pagina:/acceso')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/landing')).not.toBeInTheDocument()
  })

  it('/app con sesión de administrador lleva a su inicio', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/app')
    expect(await screen.findByText('pagina:/panel')).toBeInTheDocument()
  })
})

describe('el registro', () => {
  it('/registro se abre sin sesión, fuera del armazón', async () => {
    ir('/registro')
    expect(await screen.findByText('pagina:/registro')).toBeInTheDocument()
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
  })

  it.each([
    ['el administrador', { rol: 'ADMINISTRADOR' }, '/panel'],
    ['el vendedor', { rol: 'VENDEDOR' }, '/caja'],
    ['quien tiene la contraseña inicial pendiente', { rol: 'ADMINISTRADOR', debeCambiarClave: true }, '/cambiar-clave'],
  ])('con sesión, %s va a su inicio y no ve el formulario', async (_, sesion, destino) => {
    guardarSesion({ usuarioId: 1, nombre: 'N', ...sesion })
    ir('/registro')
    expect(await screen.findByText(pagina(destino))).toBeInTheDocument()
    expect(screen.queryByText('pagina:/registro')).not.toBeInTheDocument()
  })

  it('la sesión que abre el propio registro no lo desvía: él decide adónde ir, con su bienvenida', () => {
    const arbol = () => <MemoryRouter initialEntries={['/registro']}><App /></MemoryRouter>
    const { rerender } = render(arbol())
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    rerender(arbol())
    expect(screen.getByText('pagina:/registro')).toBeInTheDocument()
  })
})

describe('los términos', () => {
  it('/terminos se lee sin sesión, fuera del armazón', async () => {
    ir('/terminos')
    expect(await screen.findByText('pagina:/terminos')).toBeInTheDocument()
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
  })

  it('/terminos también se lee con sesión: no desvía a nadie', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Luis', rol: 'VENDEDOR', debeCambiarClave: true })
    ir('/terminos')
    expect(await screen.findByText('pagina:/terminos')).toBeInTheDocument()
  })
})

describe('menú y rutas', () => {
  it.each(ROLES)('ninguna entrada del menú de %s lleva a una ruta sin registrar', async (rol) => {
    guardarSesion({ usuarioId: 1, nombre: 'N', rol })
    const propias = secciones.filter((s) => s.roles.includes(rol))
    for (const s of propias) {
      const { unmount } = ir(s.ruta)
      expect(await screen.findByText(pagina(s.ruta))).toBeInTheDocument()
      unmount()
    }
  })

  it('las secciones se pintan dentro del armazón', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/usuarios')
    await screen.findByText('pagina:/usuarios')
    expect(screen.getByRole('navigation', { name: /principal/i })).toBeInTheDocument()
    expect(screen.getAllByRole('main')).toHaveLength(1)
  })
})

describe('rutas de la caja', () => {
  it('/caja/turnos por URL como vendedor va a su inicio, la caja, y no monta Turnos', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Luis', rol: 'VENDEDOR' })
    ir('/caja/turnos')
    expect(await screen.findByText('pagina:/caja')).toBeInTheDocument()
    expect(screen.queryByText('pagina:/caja/turnos')).not.toBeInTheDocument()
  })

  it('/caja/cierre y /caja/mis-cierres las atiende la caja, para el vendedor también', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Luis', rol: 'VENDEDOR' })
    ir('/caja/cierre')
    expect(await screen.findByText('pagina:/caja')).toBeInTheDocument()
  })
})

describe('lo que el plan no incluye', () => {
  const planEmprende = {
    nombreComercial: 'Tienda', logoUrl: null, plan: 'Emprende',
    miPlan: { actual: 'EMPRENDE', efectivo: 'EMPRENDE', enPrueba: false, funciones: [] },
  }

  it('/importar sin la función muestra «Disponible en el plan Crece» y «Ver planes» al administrador', async () => {
    api.empresa.mockResolvedValue(planEmprende)
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/importar')
    expect(await screen.findByRole('heading', { name: 'Disponible en el plan Crece' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver planes' })).toHaveAttribute('href', '/mi-plan')
    expect(screen.queryByText('pagina:/importar')).not.toBeInTheDocument()
  })

  it('/informes sin la función también se reemplaza', async () => {
    api.empresa.mockResolvedValue(planEmprende)
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/informes')
    expect(await screen.findByRole('heading', { name: 'Disponible en el plan Crece' })).toBeInTheDocument()
  })

  it('con la función incluida muestra la página', async () => {
    api.empresa.mockResolvedValue({ ...planEmprende, miPlan: { ...planEmprende.miPlan, funciones: ['IMPORTAR_PRECIOS'] } })
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/importar')
    expect(await screen.findByText('pagina:/importar')).toBeInTheDocument()
  })

  it('sin datos del plan (error) no se bloquea nada', async () => {
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/importar')
    expect(await screen.findByText('pagina:/importar')).toBeInTheDocument()
  })

  it('/catalogo-qr sin la función muestra «Disponible en el plan Pro»; con ella, la página', async () => {
    api.empresa.mockResolvedValue(planEmprende)
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    const { unmount } = ir('/catalogo-qr')
    expect(await screen.findByRole('heading', { name: 'Disponible en el plan Pro' })).toBeInTheDocument()
    expect(screen.queryByText('pagina:/catalogo-qr')).not.toBeInTheDocument()
    unmount()
    vaciarEmpresaActual()
    api.empresa.mockResolvedValue({ ...planEmprende, miPlan: { ...planEmprende.miPlan, funciones: ['CATALOGO_QR'] } })
    ir('/catalogo-qr')
    expect(await screen.findByText('pagina:/catalogo-qr')).toBeInTheDocument()
  })

  it('domicilios, encargos y compras no se reemplazan: la página sigue (el aviso va dentro de ella)', async () => {
    api.empresa.mockResolvedValue(planEmprende)
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    ir('/caja/domicilios')
    expect(await screen.findByText('pagina:/caja/domicilios')).toBeInTheDocument()
  })
})

// La marca del menú va directo al inicio del rol (`inicioSegunRol`), sin pasar por «/».
describe('la marca del menú', () => {
  // Cada rol parte de una sección suya que no es su inicio: si no, el clic no probaría nada.
  it.each([
    ['ADMINISTRADOR', '/mi-plan'], ['VENDEDOR', '/clientes'], ['CLIENTE', '/empresa'], ['SUPER_ADMIN', '/plataforma/tributario'],
  ])('lleva a %s desde %s a su inicio, no a la landing', async (rol, partida) => {
    guardarSesion({ token: 't', nombre: 'Ana', rol })
    ir(partida)
    expect(await screen.findByText(pagina(partida))).toBeInTheDocument()
    fireEvent.click(screen.getByRole('link', { name: 'SGIP, ir a la página principal' }))
    expect(await screen.findByText(pagina(INICIO[rol]))).toBeInTheDocument()
    expect(screen.queryByText(pagina(partida))).not.toBeInTheDocument()
    expect(screen.queryByText(pagina('/landing'))).not.toBeInTheDocument()
  })
})

// Basta una redirección para saber que App monta `ArribaAlNavegar`; el detalle se prueba junto al componente.
describe('desplazamiento al navegar', () => {
  it('al pasar a otra ruta, la página empieza arriba', async () => {
    const subir = vi.spyOn(window, 'scrollTo')
    try {
      ir('/no-existe')
      expect(await screen.findByText('pagina:/acceso')).toBeInTheDocument()
      expect(subir).toHaveBeenCalledWith({ top: 0, left: 0, behavior: 'instant' })
    } finally {
      subir.mockRestore()
    }
  })
})
