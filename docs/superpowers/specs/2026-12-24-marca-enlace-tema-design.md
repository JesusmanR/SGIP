# La marca lleva a la página principal y la landing tiene botón de tema (diseño corto)

Pedido del usuario (2026-12-24): «el logo y nombre SGIP debe remitir a la página principal y si no está logueado, el modo
oscuro debe poderse activar desde la página principal».

## Intención

- La «S» y el nombre SGIP son la puerta de regreso a casa, como en casi cualquier sitio. Hoy solo lo son en la cabecera
  de la landing (`#inicio`). En el menú, en las pantallas de acceso y en el pie de la landing no llevan a ninguna parte.
- Quien llega sin sesión ve la landing en el tema de su sistema y no puede cambiarlo. En la app sí puede, con el
  `BotonTema` de la barra.

## Qué se construye

1. **`MarcaSgip` es un enlace.** Lleva a `/`. La ruta `/` ya decide adónde ir (`Principal` en `App.jsx`): sin sesión
   muestra la landing y con sesión lleva al inicio del rol (`IrAlInicio`). Pasa en todos sus usos: `MenuLateral`,
   `PanelDeMarca`, `Acceso`, `CambiarClave`, `RecuperarClave`, `Registro` y `Terminos`.
   - En la landing (cabecera y pie) lleva a `#inicio`, porque ya es la página principal y basta con subir al principio.
   - Nombre accesible: «SGIP, ir a la página principal».
   - Con el menú plegado el nombre visible se oculta, pero el enlace conserva su nombre accesible.
   - Se ve como hoy: sin subrayado y con el mismo color. Tiene un foco visible y un hover discreto que sale de los
     tokens.
2. **Botón de tema en la landing.** Es el mismo `BotonTema` de la app, en la cabecera de la landing. En el celular se
   ve sin abrir «Menú». Comparte la clave `sgip.tema`, así que la elección pasa a la app y vuelve de ella.
   - Las capturas del panel (portada y póster del video) cambian al instante con el tema. Hoy lo leen una sola vez
     (`useState(temaOscuro)`). Se cambia por un hook `useTemaOscuro()` que observa `data-tema` en `<html>`.

> **Ajuste del 2026-12-26:** en el menú con sesión, la marca lleva directo al inicio del rol
> (`inicioSegunRol`) para no volver a montar la Caja y perder la venta en curso. Ver la decisión 7 del plan.

## Fuera de alcance

- Botón de tema en `/acceso`, `/registro` y el resto de pantallas sin sesión. El usuario pidió «la página principal».
  La elección hecha en la landing también vale en ellas, porque `iniciarTema` la lee.
- La vitrina pública (`/c/:clave`), que no usa `MarcaSgip`.

## Enfoques considerados

- **Prop `destino` en `MarcaSgip` (elegido).** Vale `'/'` por defecto. Si empieza con `#` se pinta un `<a href>`; si no,
  un `<Link>` de react-router. Así queda una sola pieza con el estilo del enlace en un solo lugar.
- **Envolver cada uso en su propio `<Link>`.** Son 9 sitios y en cada uno habría que repetir el nombre accesible y el
  estilo. Se descarta.
- **Botón de tema propio para la landing.** Duplicaría `BotonTema` y su lógica. Se reutiliza el existente, con su
  estilo movido o importado donde haga falta.

## Restricciones

- Colores solo de `tokens.css`. TDD. Skill `impeccable` en modo Operate.
- Chrome. Sin dependencias nuevas.
