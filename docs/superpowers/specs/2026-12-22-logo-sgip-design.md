# Logo de SGIP: diseño

Fecha: 2026-12-22 · Estado: aprobado por el usuario (1-4 «sí», más «úsalo como favicon»)

## Intención
El usuario entregó el logo de SGIP (imagen de presentación `Downloads/72ba7f69-1510-4d06-a8eb-0920bb0a8c6d.webp`,
1152×864) y pidió usarlo en la app y como favicon. Reemplaza el sello de tres barras (`.marca-sello`).

## El logo
Una «S» formada por un toldo de tienda arriba (cinco festones, alternando morado claro y naranja, sobre una
franja morada) que baja como cinta (morado que pasa a naranja en la curva) y termina abajo en una caja de
producto con un chulo. Al lado, la palabra «SGIP» en morado. Colores muestreados: morado `#6C54DF`/`#6A55D7`,
morado claro `#A996FC`, naranja `#FF9D2C`, naranja claro `#FFB662`, tinta `#1E1C34`.

## Decisiones
- **Redibujo vectorial** (aprobado): la imagen es pequeña (la «S» mide ~250 px) y se vería borrosa a 512 o a 32.
  Se redibuja a mano en SVG, fiel a la imagen. Si el usuario entrega el original vectorial, lo reemplaza.
- **Dónde** (aprobado): ícono de la app instalada (192, 512, maskable, iPhone), favicon de la pestaña, arriba del
  menú lateral, panel de «Iniciar sesión» (y las pantallas que reutilizan `.acceso-logo`: cambiar clave, términos),
  encabezado de la landing y el aviso sin conexión de `sw.js`.
- **Ícono de app** (aprobado): la «S» blanca/clara sobre cuadrado morado redondeado, como el ícono de la esquina
  de la imagen. Maskable y iPhone a sangre y opacos.
- **Favicon** (pedido): la «S» a color sobre transparente; a 32 px se simplifica lo necesario para leerse (el
  toldo y la cinta mandan; la caja puede quedar como silueta).
- **Nombre**: solo «SGIP» junto a la «S». El subtítulo de la imagen («Sistema de Gestión de Productos») no se usa:
  el nombre del proyecto es «Sistema de Gestión de Inventario de Productos».
- **Colores**: el naranja es nuevo y vive solo dentro del logo. Se agregan a `tokens.css` como `--marca-morado`,
  `--marca-morado-claro`, `--marca-naranja` y `--marca-naranja-claro` (referencia de marca, no para botones), y
  una prueba exige que los SVG del logo usen solo esos colores (y blanco).
- **Temas**: la «S» a color se ve igual en claro y oscuro; se revisa su contraste sobre `--menu-fondo` oscuro.

## Anti-metas
- Que el logo se vea borroso o pixelado en algún tamaño.
- Usar el naranja fuera del logo, o los logos de Black Steel Parts.
- Romper las pruebas de la web instalable (íconos, colores contra tokens, aviso sin conexión).

## Documentos
ADR-0040 y el manual técnico dejan de decir «el ícono es el sello del menú»; nota en ADR-0026 (acento morado)
sobre el naranja de marca. Las capturas viejas de los manuales quedan como pendiente aparcado.
