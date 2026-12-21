// Los términos de uso y la política de datos que muestra /terminos y que se aceptan en /registro.
//
// Todo cambio del texto cambia `version` y `fecha`, también completar los datos del responsable, y con ellas la
// constante del servidor (`TerminosDelServicio.VERSION`): la cuenta guarda solo la versión, y si no cambiara, una
// misma versión señalaría dos textos.

/** @type {{ version: string, fecha: string, responsable: { nombre: string | null, documento: string | null, correo: string | null }, secciones: { titulo: string, parrafos: string[] }[] }} */
export const TERMINOS = {
  version: '2026-12-21',
  fecha: '21 de diciembre de 2026',
  // Los da el dueño de SGIP antes de publicar en internet. No se inventan: mientras falten, la página lo dice.
  responsable: { nombre: null, documento: null, correo: null },
  secciones: [
    {
      titulo: 'Qué es SGIP y cómo funciona la prueba gratis',
      parrafos: [
        'SGIP es un sistema para llevar el inventario, los precios, la caja, los clientes y las cotizaciones de un negocio.',
        'Al crear tu cuenta tienes 30 días de prueba con todas las funciones. No pedimos tarjeta.',
        'Cuando la prueba termina puedes seguir viendo tu información, pero no registrar ventas ni cambios hasta que elijas un plan y quede activado. Elegir un plan no te cobra nada por sí solo.',
      ],
    },
    {
      titulo: 'Qué puedes y qué no puedes hacer',
      parrafos: [
        'Puedes usar SGIP para tu negocio y crear cuentas para las personas que trabajan contigo, hasta el número de usuarios de tu plan.',
        'Te toca escribir datos verdaderos, cuidar tu contraseña y responder por lo que hagan las cuentas que crees.',
        'No puedes registrar un negocio que no es tuyo o que no te autorizaron a registrar, usar el correo o el documento de otra persona, intentar ver los datos de otros negocios ni usar SGIP para algo que la ley prohíbe. Si pasa, la cuenta se puede desactivar.',
        'SGIP te ayuda a calcular precios, impuestos y totales, pero revisarlos y cumplir con la DIAN y con tus clientes le corresponde a tu negocio.',
      ],
    },
    {
      titulo: 'Qué datos guardamos y para qué',
      parrafos: [
        'De tu negocio guardamos el nombre, el documento, la ciudad, el teléfono y el correo de contacto y, si los agregas, el nombre comercial, la dirección y el logo. Sirven para crear tu cuenta, ponerlos en tus recibos y escribirte sobre tu plan.',
        'De ti y de las personas a las que les crees una cuenta guardamos el nombre, el correo y la contraseña. Sirven para dejarlos entrar y para saber quién hizo cada cosa. La contraseña no se guarda tal como la escribes, sino transformada.',
        'Cuando alguien entra, intenta entrar, intenta registrarse o recupera su contraseña, guardamos el correo, la fecha y la dirección de internet (IP) desde donde lo hizo. Cuando se abre una sesión, al entrar o al crear la cuenta, guardamos también qué navegador y qué tipo de equipo se usó. Sirve para proteger las cuentas.',
        'También guardamos lo que registras al trabajar, como productos, ventas, clientes y proveedores. Sirve para mostrártelo y para hacer tus informes.',
        'Para mantener abierta tu sesión usamos una cookie, un dato pequeño que queda en tu navegador. Al aceptar este texto guardamos su versión y la fecha en que lo aceptaste.',
      ],
    },
    {
      titulo: 'Tus derechos sobre tus datos',
      parrafos: [
        'La Ley 1581 de 2012 te da derecho a conocer, actualizar y corregir tus datos, a pedir prueba de la autorización que diste y a saber para qué se han usado. También puedes retirar tu autorización o pedir que los borren, si ninguna ley o contrato obliga a conservarlos. Puedes consultarlos gratis al menos una vez al mes.',
        'Los datos de contacto de tu negocio los corriges tú en «Mi empresa». Para lo demás, escribe al correo del responsable, que está al comienzo de esta página: di quién eres y qué necesitas.',
        'La ley da hasta 10 días hábiles para responder una consulta y hasta 15 días hábiles para un reclamo. Si no alcanzamos, te avisamos el motivo y la nueva fecha, que no puede pasar de 5 días hábiles más para una consulta ni de 8 para un reclamo.',
        'Si después de eso no quedas conforme, puedes presentar una queja ante la Superintendencia de Industria y Comercio.',
      ],
    },
    {
      titulo: 'Los datos de tus clientes',
      parrafos: [
        'Si guardas datos de tus clientes, como su nombre, documento, teléfono o dirección, tu negocio es el responsable de esos datos ante ellos y ante la ley. SGIP los guarda por encargo de tu negocio.',
        'Pídeles permiso antes de guardarlos, guarda solo los que necesites y atiende tú a quien te pida verlos, corregirlos o borrarlos.',
      ],
    },
  ],
}
