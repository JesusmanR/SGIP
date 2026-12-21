# CU-37 Registrar mi negocio

| Campo | Valor |
|---|---|
| Identificador | CU-37 |
| Actor principal | Dueño o responsable de un negocio que todavía no tiene cuenta |
| Módulo | Seguridad / Plataforma |
| Requisitos relacionados | RF-36 (ampliado, ADR-0039) |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Una persona crea sola la cuenta de su negocio, sin esperar a la plataforma, y queda dentro de su panel con 30 días de prueba con todas las funciones.

## Precondiciones

- La persona no tiene una sesión abierta en ese navegador; si la tiene, el sistema la lleva a su inicio.
- Ni su correo ni el documento del negocio están registrados.

## Flujo básico

1. En la página de inicio pulsa «Comenzar gratis», o en el acceso «Créala gratis». Se muestra «Crea tu cuenta gratis».
2. En «Tu negocio» escribe «Nombre del negocio», elige el «Documento» (NIT o CC) y escribe el «Número», sin dígito de verificación. «Ciudad» y «Teléfono» son opcionales.
3. En «Tu cuenta de administrador» escribe «Tu nombre», «Correo», «Contraseña» (al menos 8 caracteres) y «Repite la contraseña».
4. Marca «Acepto los términos de uso y la política de datos». El enlace los abre en otra pestaña.
5. Pulsa «Crear mi cuenta» (mientras se envía dice «Creando tu cuenta…»).
6. El sistema crea la empresa en prueba, con su administrador, guarda qué versión de los términos aceptó y abre la sesión.
7. Lo lleva al Panel con el aviso «Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.» y dos enlaces: «Agrega tus productos» y «Crea a tus vendedores».

## Flujos alternos

- A1. «¿Ya tienes cuenta? Inicia sesión» lleva a CU-01.
- A2. «Cerrar aviso» quita la bienvenida. Tampoco vuelve a salir al recargar.
- A3. En cualquier momento de la prueba, o cuando ya terminó, la insignia de arriba («Elige tu plan») lleva a «Mi plan». Pulsa «Elegir este plan» en el que quiera y la tarjeta dice «Plan elegido». Puede cambiarlo hasta que la plataforma lo active (CU-30).

## Flujos de excepción

- E1. Falta un dato o está mal escrito: cada campo muestra su motivo, el cursor va al primero y no se envía nada. Por ejemplo, «Las contraseñas no coinciden.» o «Para crear tu cuenta tienes que aceptar los términos.»
- E2. El correo ya existe: «Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.», con el enlace «Iniciar sesión».
- E3. El documento ya existe: «Ya hay un negocio registrado con ese número de documento.»
- E4. Más de 10 intentos en una hora desde la misma conexión: «Hiciste muchos intentos de registro. Espera una hora y vuelve a intentarlo.»
- E5. Los términos cambiaron con la página abierta: «Los términos cambiaron. Recarga la página y léelos de nuevo.»
- E6. Sin conexión: «No se pudo conectar con el servidor.»

Ningún error borra lo que ya se escribió.

## Postcondiciones

- Existe la empresa, en prueba y con el plan Emprende guardado, con sus medios de pago, su «Consumidor final» y su administrador.
- Hay una sesión abierta con ese administrador. No tiene que cambiar la contraseña: la acaba de elegir.
- El alta queda en la bitácora de la plataforma con el propio administrador como responsable.

## Reglas de negocio

- La prueba dura 30 días contados desde el día siguiente (ADR-0031) y tiene todas las funciones del plan Pro.
- Quien se registra no puede elegir su rol, su plan guardado, su estado ni la fecha en que vence la prueba.
- O queda todo creado, o no queda nada.
- Elegir un plan no cobra nada: deja una solicitud que la plataforma atiende.
- El correo no se verifica todavía. Es una condición para publicar SGIP en internet (ADR-0039).

[Volver al catálogo](README.md)
