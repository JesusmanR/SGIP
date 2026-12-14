import { useEffect, useId, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import Categorias from '../componentes/Categorias.jsx'
import BarraFiltros from '../componentes/comun/BarraFiltros.jsx'
import EncabezadoPagina from '../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../componentes/comun/EstadoError.jsx'
import EstadoVacio from '../componentes/comun/EstadoVacio.jsx'
import InsigniaEstado from '../componentes/comun/InsigniaEstado.jsx'
import Paginacion from '../componentes/comun/Paginacion.jsx'
import TablaOTarjetas from '../componentes/comun/TablaOTarjetas.jsx'
import FormularioProducto from '../componentes/FormularioProducto.jsx'
import UsoDelPlan from '../componentes/UsoDelPlan.jsx'
import Galeria from '../componentes/Galeria.jsx'
import SubirImagen from '../componentes/SubirImagen.jsx'
import { api } from '../servicios/api.js'
import { costoEnPesos, porcentaje } from '../servicios/formato.js'
import { subirImagenes } from '../servicios/subidas.js'
import { esAdministrador } from '../servicios/sesion.js'
import AvisosProducto from './catalogo/AvisosProducto.jsx'
import PrecioAnotado from './catalogo/PrecioAnotado.jsx'
import TarjetaProducto from './catalogo/TarjetaProducto.jsx'
import {
  ESTADOS, TONO_DE_STOCK, esCostoProvisional, guardarVista, impuestoDelProducto, leerVista,
} from './catalogo/ayudas.js'
import '../estilos/catalogo.css'

/** Pantalla P-03 · Catálogo de productos. */

export default function Catalogo() {
  // Una sola respuesta del servidor: { elementos, pagina, tamano, total }. Hasta que llega la primera es null.
  const [respuesta, setRespuesta] = useState(null)
  const productos = respuesta?.elementos ?? []
  // La página (desde 0) vive aquí y no en la URL: «Atrás» se comporta como siempre.
  const [pagina, setPagina] = useState(0)
  // El buscador de la barra superior abre /catalogo?busqueda=<texto>: el texto se recorta y se limita a 100
  // caracteres. La dirección conserva el parámetro (se puede compartir); escribir en el campo no la cambia.
  const [params, setParams] = useSearchParams()
  const busquedaDeLaUrl = (params.get('busqueda') ?? '').trim().slice(0, 100).trim()
  // Último texto ya pedido: el retardo solo hace falta cuando el texto cambió desde entonces.
  // Al abrir con una búsqueda en la dirección, la primera consulta no espera.
  const textoPedido = useRef(busquedaDeLaUrl)
  const [busqueda, setBusqueda] = useState(busquedaDeLaUrl)
  // Los tres filtros del RF-16. Vacío significa «sin filtrar», y el
  // cliente del API los descarta antes de armar la consulta.
  const [categoria, setCategoria] = useState('')
  const [proveedor, setProveedor] = useState('')
  // El Panel enlaza a /catalogo?estado=CRITICO: solo vale un estado conocido, y la URL no se vuelve a tocar.
  const [estado, setEstado] = useState(() => {
    const deLaUrl = params.get('estado')
    return deLaUrl !== null && Object.hasOwn(ESTADOS, deLaUrl) ? deLaUrl : ''
  })
  // Cada filtro se asocia a su etiqueta con for/id y va fuera de ella: si la etiqueta envuelve un <select>,
  // Chromium suma la opción elegida al nombre («Categoría Todas») y no se encuentra por su etiqueta (O-4).
  const idFiltro = useId()
  // Estado de los selectores de filtro y de los diálogos abiertos (galería, edición, alta, categorías).
  const [categorias, setCategorias] = useState([])
  const [proveedores, setProveedores] = useState([])
  // `error` es el de la lista y la reemplaza; `aviso` es el de una acción
  // (subir una imagen) y se dice sobre la lista, que sigue ahí.
  const [error, setError] = useState(null)
  const [aviso, setAviso] = useState(null)
  const [cargando, setCargando] = useState(true)
  const [intento, setIntento] = useState(0)
  const esAdmin = esAdministrador()
  const [galeria, setGaleria] = useState(null)
  const [editando, setEditando] = useState(null)
  const [creando, setCreando] = useState(false)
  const [panelCategorias, setPanelCategorias] = useState(false)
  const [vista, setVista] = useState(leerVista)

  // Si el parámetro cambia con la pantalla ya abierta (se buscó desde la barra estando aquí), el campo toma el
  // texto nuevo y corre la espera de siempre. Solo reacciona al parámetro, no a lo que se teclea.
  useEffect(() => {
    // Efecto 0: sincroniza el campo con ?busqueda= cuando la dirección cambia.
    setBusqueda(busquedaDeLaUrl)
    setPagina(0)
  }, [busquedaDeLaUrl])

  // El botón «Nuevo» de la barra abre /catalogo?nuevo=1: se abre el alta (solo el administrador crea productos)
  // y se quita únicamente `nuevo` de la dirección, sin apilar historial y conservando busqueda y estado.
  const pideAlta = params.get('nuevo') !== null
  useEffect(() => {
    // Efecto 0b: atiende ?nuevo= una sola vez y lo borra de la dirección.
    if (!pideAlta) return
    if (esAdmin) setCreando(true)
    setParams((previos) => {
      const siguientes = new URLSearchParams(previos)
      siguientes.delete('nuevo')
      return siguientes
    }, { replace: true })
  }, [pideAlta, esAdmin, setParams])

  // Las listas de los selectores se piden una sola vez: no cambian
  // mientras se teclea en el buscador.
  //
  // Van en peticiones separadas: los proveedores solo los puede pedir el
  // administrador, y si compartieran promesa el 403 de quien vende se
  // llevaría por delante también las categorías.
  useEffect(() => {
    let vigente = true
    // Que falle el relleno de un selector no debe tapar el catálogo: se
    // queda sin opciones y el resto funciona.
    // 1. Categorías para el filtro; 2. proveedores solo si es administrador (los demás roles recibirían 403).
    api.categorias()
      .then((cs) => { if (vigente) setCategorias(cs) })
      .catch(() => {})
    if (esAdmin) {
      api.proveedores()
        .then((ps) => { if (vigente) setProveedores(ps) })
        .catch(() => {})
    }
    return () => { vigente = false }
  }, [esAdmin])

  useEffect(() => {
    let vigente = true
    // Se espera a que el usuario deje de escribir: una consulta por pulsación castiga a la base de datos sin
    // que nadie lo note en desarrollo, y sí en una tienda con el inventario cargado. Cambiar de página o de
    // lista desplegable pide en seguida.
    const espera = busqueda === textoPedido.current ? 0 : 300
    // 3. Consulta de la página: `vigente` descarta respuestas de peticiones ya reemplazadas por un filtro o página nuevos.
    const temporizador = setTimeout(() => {
      textoPedido.current = busqueda
      setCargando(true)
      api.catalogoPagina({ busqueda, categoria, proveedor, estado, pagina })
        .then((r) => {
          if (!vigente) return
          // Una página que ya no existe (se borraron productos) no es «catálogo vacío»: se vuelve a la primera.
          if (r.elementos.length === 0 && r.total > 0 && pagina > 0) { setPagina(0); return }
          setRespuesta(r); setError(null); setCargando(false)
        })
        .catch((e) => { if (vigente) { setError(e.message); setCargando(false) } })
    }, espera)
    return () => { vigente = false; clearTimeout(temporizador) }
  }, [busqueda, categoria, proveedor, estado, pagina, intento])

  // El proveedor reservado agrupa lo que nació sin proveedor (p. ej. un producto
  // creado al vender). Solo el administrador recibe la lista de proveedores, así que
  // quien vende no ve la marca; es lo esperado.
  const reservadoId = proveedores.find((p) => p.nit === 'SIN-PROVEEDOR')?.id
  const hayFiltro = Boolean(busqueda || categoria || proveedor || estado)
  // Acciones pequeñas de la pantalla: limpiar filtros, abrir galería, cambiar de vista (tabla/tarjetas) y reintentar.
  const limpiarFiltros = () => {
    // Ya no hay texto que esperar: la lista se pide en seguida.
    textoPedido.current = ''
    setBusqueda(''); setCategoria(''); setProveedor(''); setEstado(''); setPagina(0)
  }
  // Un filtro nuevo parte de la primera página, en el mismo manejador: así no sale una petición con filtro nuevo y página vieja.
  const alFiltrar = (poner, valor) => { poner(valor); setPagina(0) }
  const cambiarFilas = (cambio) =>
    setRespuesta((r) => r && { ...r, elementos: cambio(r.elementos) })
  const abrirGaleria = (p) => setGaleria({ id: p.productoId, nombre: p.nombre })
  const cambiarVista = (siguiente) => { setVista(siguiente); guardarVista(siguiente) }
  const reintentar = () => { setError(null); setCargando(true); setIntento((n) => n + 1) }

  /** Sube las imágenes elegidas en el recuadro de una fila y deja la primera como principal. */
  async function subirDeLaFila(p, archivos) {
    setAviso(null)
    // 1. Se suben los archivos de uno en uno (servicios/subidas.js).
    const { creadas, problemas } = await subirImagenes(p.productoId, archivos)

    // La primera de la tanda pasa a ser la principal: el recuadro que tocaste
    // muestra la primera que elegiste, que es lo que cabe esperar. Para
    // cambiarla después está la galería.
    // 2. La primera subida pasa a ser la principal, en el servidor y en la fila (sin recargar toda la lista).
    const primera = creadas[0]
    if (primera && !primera.principal) {
      await api.hacerPrincipal(primera.id)
    }
    if (primera) {
      cambiarFilas((filas) => filas.map((f) =>
        f.productoId === p.productoId
          ? { ...f, tieneImagen: 1, imagenPrincipalId: primera.id }
          : f))
    }
    // Lo que no entró se dice archivo por archivo. Sin esto el rechazo del
    // servidor no se veía y parecía que todo se había aceptado.
    if (problemas.length > 0) setAviso(problemas.join(' · '))
  }

  /**
   * Las columnas. Costo, margen y acciones son del administrador: a quien vende
   * el servidor ni siquiera le manda el costo (`ProductoParaVenta`), y aquí
   * tampoco se pinta nada que lo insinúe.
   *
   * Cada celda va envuelta en un solo bloque: en celular la fila pasa a tarjeta
   * y el rótulo de la celda se pone en una columna aparte del contenido.
   */
  const columnas = [
    {
      clave: 'imagen',
      titulo: 'Imagen',
      render: (p) => (
        <div className="celda">
          <SubirImagen
            // La dirección lleva el identificador de la imagen, no el del
            // producto. Así cambiar de principal cambia la dirección, y la
            // caché no puede servir la anterior aunque quiera.
            src={p.imagenPrincipalId ? `/api/v1/imagenes/${p.imagenPrincipalId}/miniatura` : null}
            alt={`Imagen de ${p.nombre}`}
            puedeEditar={esAdmin}
            onFallo={setAviso}
            multiple
            ayuda={`Subir imágenes de ${p.nombre}. Puedes elegir varias; la primera será la principal.`}
            onSubir={(archivos) => subirDeLaFila(p, archivos)}
          />
        </div>
      ),
    },
    {
      clave: 'producto',
      titulo: 'Producto',
      principal: true,
      render: (p) => (
        <div className="celda celda-producto">
          <span className="producto-nombre">
            {p.nombre}{p.presentacion ? ` · ${p.presentacion}` : ''}
          </span>
          <AvisosProducto producto={p} esAdmin={esAdmin} reservadoId={reservadoId} />
          {/* El código va bajo el nombre. El SKU solo aparece cuando difiere:
              por omisión se copia del código y repetirlo sería ruido. */}
          <span className="sub-linea">
            Cód. {p.codigo}
            {p.sku && p.sku !== p.codigo ? ` · SKU ${p.sku}` : ''}
          </span>
          {/* Quien vende no puede añadir imágenes: sin ninguna, no se le
              ofrece un botón que no lleva a nada que pueda hacer. */}
          {(esAdmin || p.tieneImagen === 1) && (
            <button
              type="button"
              className="enlace"
              aria-label={`${p.tieneImagen === 1 ? 'Ver' : 'Añadir'} imágenes de ${p.nombre}`}
              onClick={() => abrirGaleria(p)}
            >
              {p.tieneImagen === 1 ? 'ver imágenes' : 'añadir imágenes'}
            </button>
          )}
        </div>
      ),
    },
    { clave: 'categoria', titulo: 'Categoría', render: (p) => <div className="celda">{p.categoria}</div> },
    ...(esAdmin ? [
      {
        clave: 'costo',
        titulo: 'Costo',
        numerica: true,
        render: (p) => <div className="celda">{costoEnPesos(p.costo)}</div>,
      },
      {
        // Sin precio no hay margen de cero: hay un precio que falta, y eso es
        // lo que se dice.
        clave: 'margen',
        titulo: 'Ganancia',
        numerica: true,
        render: (p) => (
          <div className="celda">
            {p.precioContado == null
              ? 'Falta el precio de venta'
              : porcentaje(p.margenContado)}
            {p.margenCredito != null
              && Number(p.margenCredito) !== Number(p.margenContado) && (
              <span className="sub-linea">
                a crédito {porcentaje(p.margenCredito)}
              </span>
            )}
          </div>
        ),
      },
    ] : []),
    {
      // Bajo cada precio va su total con impuesto, y solo cuando difiere: si el
      // producto está excluido, el total es el precio y repetirlo sería ruido.
      clave: 'contado',
      titulo: 'Contado',
      numerica: true,
      render: (p) => (
        <div className="celda celda-precio">
          <PrecioAnotado
            precio={p.precioContado}
            total={p.totalContado}
            cerca={p.cercaUmbral}
            base={p.baseContado}
            impuesto={impuestoDelProducto(p)}
          />
        </div>
      ),
    },
    {
      clave: 'credito',
      titulo: 'Crédito',
      numerica: true,
      render: (p) => (
        <div className="celda celda-precio">
          <PrecioAnotado
            precio={p.precioCredito}
            total={p.totalCredito}
            cerca={p.cercaUmbralCredito}
            base={p.baseCredito}
            impuesto={impuestoDelProducto(p)}
            cruza={p.cruzaUmbralEnCredito === 1}
          />
        </div>
      ),
    },
    {
      clave: 'existencia',
      titulo: 'Existencias',
      numerica: true,
      render: (p) => (
        <div className="celda">
          {p.existencia}
          {p.existenciaMinima != null && (
            <span className="sub-linea">mín. {p.existenciaMinima}</span>
          )}
        </div>
      ),
    },
    {
      clave: 'estado',
      titulo: 'Estado',
      render: (p) => (
        <div className="celda">
          <InsigniaEstado tono={TONO_DE_STOCK[p.estadoStock]}>
            {ESTADOS[p.estadoStock] ?? p.estadoStock}
          </InsigniaEstado>
        </div>
      ),
    },
    ...(esAdmin ? [{
      clave: 'acciones',
      titulo: 'Acciones',
      render: (p) => (
        <div className="celda">
          <button
            type="button"
            className="boton secundario"
            aria-label={`Editar ${p.nombre}`}
            onClick={() => setEditando(p)}
          >
            Editar
          </button>
        </div>
      ),
    }] : []),
  ]

  return (
    <>
      {galeria && (
        <Galeria
          productoId={galeria.id}
          nombre={galeria.nombre}
          puedeEditar={esAdmin}
          onCerrar={() => setGaleria(null)}
          onCambio={(frescas) => {
            // La fila se entera de cuál es ahora la principal, no solo de
            // que algo cambió: es el identificador el que forma la
            // dirección de la miniatura.
            const principal = frescas.find((i) => i.principal)
            cambiarFilas((filas) => filas.map((f) =>
              f.productoId === galeria.id
                ? { ...f, tieneImagen: frescas.length > 0 ? 1 : 0,
                  imagenPrincipalId: principal?.id ?? null }
                : f))
          }}
        />
      )}
      {editando && (
        <FormularioProducto
          producto={editando}
          categorias={categorias}
          proveedores={proveedores}
          onCerrar={() => setEditando(null)}
          onActualizado={(actual) => {
            // Se trajeron los datos vigentes tras un conflicto: la fila los
            // muestra aunque luego se cancele, y la próxima edición parte de
            // la versión nueva en lugar de dar otro conflicto.
            cambiarFilas((filas) => filas.map((f) =>
              f.productoId === actual.productoId ? actual : f))
          }}
          onGuardado={(fresco) => {
            // Se reemplaza la fila con lo que devolvió el servidor, no
            // con lo que se envió: cambiar el costo cambia el precio de
            // venta, y ese lo calcula la vista.
            cambiarFilas((filas) => filas.map((f) =>
              f.productoId === fresco.productoId ? fresco : f))
            setEditando(null)
          }}
        />
      )}
      {creando && (
        <FormularioProducto
          modo="crear"
          categorias={categorias}
          proveedores={proveedores}
          onCerrar={() => setCreando(false)}
          onGuardado={() => {
            // Se vuelve a la primera página y se recarga: así el total y los filtros quedan bien,
            // y el orden por nombre lo pone el servidor.
            setCreando(false)
            setPagina(0)
            setIntento((n) => n + 1)
          }}
        />
      )}
      {panelCategorias && (
        <Categorias
          onCerrar={() => setPanelCategorias(false)}
          onCambio={(frescas) => {
            setCategorias(frescas)
            // Si la categoría por la que se estaba filtrando dejó de
            // existir, el filtro se suelta: mantenerlo dejaría la tabla
            // vacía sin explicar por qué.
            if (categoria && !frescas.some((c) => String(c.id) === String(categoria))) {
              alFiltrar(setCategoria, '')
            }
          }}
        />
      )}
      <div className="contenido seccion-catalogo">
        <EncabezadoPagina
          titulo="Catálogo"
          subtitulo="Consulta productos, precios y existencias."
          acciones={esAdmin && (
            <>
              <button type="button" className="boton secundario" onClick={() => setPanelCategorias(true)}>
                Categorías
              </button>
              <button type="button" className="boton" onClick={() => setCreando(true)}>
                Nuevo producto
              </button>
            </>
          )}
        />

        {/* Solo quien crea productos necesita saber cuántos le quedan. */}
        {esAdmin && <UsoDelPlan que="productos" />}

        <BarraFiltros
          busqueda
          alLimpiar={hayFiltro ? limpiarFiltros : undefined}
          textoLimpiar="Limpiar filtros"
        >
          <div className="campo">
            <label htmlFor={`${idFiltro}-busqueda`}><span>Buscar por nombre, código o SKU</span></label>
            <input id={`${idFiltro}-busqueda`} value={busqueda} onChange={(e) => alFiltrar(setBusqueda, e.target.value)} />
          </div>

          <div className="campo">
            <label htmlFor={`${idFiltro}-categoria`}><span>Categoría</span></label>
            <select id={`${idFiltro}-categoria`} value={categoria} onChange={(e) => alFiltrar(setCategoria, e.target.value)}>
              <option value="">Todas</option>
              {categorias.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
            </select>
          </div>

          {/* El proveedor, como el costo, es del administrador: la API
              rechaza el filtro a quien vende, así que ni se ofrece. */}
          {esAdmin && (
            <div className="campo">
              <label htmlFor={`${idFiltro}-proveedor`}><span>Proveedor</span></label>
              <select id={`${idFiltro}-proveedor`} value={proveedor} onChange={(e) => alFiltrar(setProveedor, e.target.value)}>
                <option value="">Todos</option>
                {proveedores.map((p) => (
                  <option key={p.id} value={p.id}>{p.razonSocial ?? p.nombre}</option>
                ))}
              </select>
            </div>
          )}

          <div className="campo">
            <label htmlFor={`${idFiltro}-existencia`}><span>Existencia</span></label>
            <select id={`${idFiltro}-existencia`} value={estado} onChange={(e) => alFiltrar(setEstado, e.target.value)}>
              <option value="">Cualquiera</option>
              {Object.entries(ESTADOS).map(([valor, texto]) => (
                <option key={valor} value={valor}>{texto}</option>
              ))}
            </select>
          </div>
        </BarraFiltros>

        {aviso && <div className="aviso error" role="alert">{aviso}</div>}

        {error && <EstadoError error={error} alReintentar={reintentar} />}

        {!error && cargando && productos.length === 0 && (
          <EstadoCarga mensaje="Cargando el catálogo…" />
        )}

        {!error && !cargando && productos.length === 0 && (
          hayFiltro
            ? (
              <EstadoVacio
                titulo="Ningún producto coincide con los filtros."
                detalle="Prueba con otra búsqueda o quita los filtros con «Limpiar filtros», arriba."
              />
            )
            : <EstadoVacio titulo="El catálogo está vacío." />
        )}

        {!error && productos.length > 0 && (
          <>
            <div className="catalogo-herramientas">
              <div className="catalogo-vista" role="group" aria-label="Vista de la lista">
                {[['tabla', 'Tabla'], ['tarjetas', 'Tarjetas']].map(([valor, texto]) => (
                  <button
                    key={valor}
                    type="button"
                    className="catalogo-vista-opcion"
                    aria-pressed={vista === valor}
                    onClick={() => cambiarVista(valor)}
                  >
                    {texto}
                  </button>
                ))}
              </div>
            </div>

            {vista === 'tarjetas' ? (
              <ul className="catalogo-tarjetas" aria-label="Productos">
                {productos.map((p) => (
                  <TarjetaProducto
                    key={p.productoId}
                    producto={p}
                    esAdmin={esAdmin}
                    reservadoId={reservadoId}
                    alEditar={setEditando}
                    alAbrirGaleria={abrirGaleria}
                    alSubir={subirDeLaFila}
                    alFallar={setAviso}
                  />
                ))}
              </ul>
            ) : (
              <TablaOTarjetas
                etiqueta="Productos del catálogo"
                filas={productos}
                claveFila={(p) => p.productoId}
                columnas={columnas}
              />
            )}

            {respuesta && (
              <Paginacion
                etiqueta="Páginas del catálogo"
                pagina={respuesta.pagina}
                total={respuesta.total}
                tamano={respuesta.tamano}
                singular="producto"
                plural="productos"
                alCambiar={setPagina}
              />
            )}

            {/* Sin esta línea, la anotación «sobre el precio» no se puede
                interpretar: quien no la vea en una fila no sabe si es que
                allí se aplicó la otra base o que nadie la anotó. */}
            {!cargando && (
              <p className="leyenda">
                {esAdmin ? (
                  <>
                    Los precios sin anotación se calculan como recargo sobre el costo.
                    Los marcados «sobre el precio» aplican la ganancia sobre el precio de
                    venta, de modo que un 20 % da 1.250 y no 1.200 sobre un costo de
                    1.000. Los marcados «precio escrito» se venden a esa cifra aunque
                    cambie el costo.
                  </>
                ) : (
                  // Quien vende no ve el costo ni cómo se calculó: se le dice
                  // qué significa cada anotación sin nombrar lo que no ve.
                  <>
                    «Sobre el precio» indica que la ganancia se aplicó sobre el precio de
                    venta. «Precio escrito» indica que el producto se vende a esa cifra
                    fija. «Cerca del umbral» avisa de que el impuesto podría cambiar.
                  </>
                )}
              </p>
            )}

            {!cargando && esAdmin && productos.some(esCostoProvisional) && (
              <p className="leyenda">
                «Costo pendiente de registrar» marca un producto creado al vender, con un costo provisional de 1 peso.
                Edítalo y escribe su costo real para que su ganancia sea correcta.
              </p>
            )}

            {/* La insignia sola no dice qué pasa con el producto. Esto lo
                dice, y solo cuando hay alguno marcado. */}
            {!cargando && esAdmin
              && productos.some((p) => p.tributacionSinConfigurar === 1) && (
              <p className="leyenda">
                «Impuestos sin configurar» marca un producto sin regla de IVA en una
                empresa responsable de IVA. Se vende al precio, sin impuesto, hasta que
                se cree la regla.
              </p>
            )}
          </>
        )}
      </div>
    </>
  )
}
