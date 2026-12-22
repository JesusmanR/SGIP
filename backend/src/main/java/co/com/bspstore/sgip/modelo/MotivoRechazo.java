package co.com.bspstore.sgip.modelo;

/**
 * Por qué quedó una fila en la bitácora de accesos como rechazo (o, en la recuperación de clave, qué hecho se
 * anotó).
 *
 * Se guarda por su nombre en {@code auditoria_accesos.motivo} (ver {@link AuditoriaAcceso}). Agrupa cuatro familias:
 * el ingreso con clave, la autorización con PIN, la recuperación de contraseña por correo y el registro de negocios.
 */
public enum MotivoRechazo {
    USUARIO_INEXISTENTE,
    CLAVE_INCORRECTA,
    CUENTA_BLOQUEADA,
    CUENTA_INACTIVA,
    // La autorización con PIN (ADR-0032) deja su rastro en esta misma bitácora:
    // es la misma adivinanza que la clave, hecha desde una sesión abierta.
    PIN_INCORRECTO,
    PIN_OBJETIVO_INVALIDO,
    PIN_BLOQUEADO,
    // La recuperación de la contraseña por correo (RF-65) deja su rastro en esta
    // misma bitácora. Ningún informe debe leerlos como ingresos: si uno llega a
    // usar `exitoso` como «último ingreso», tiene que filtrar RECUPERACION_*.
    RECUPERACION_SOLICITADA,
    RECUPERACION_CORREO_INEXISTENTE,
    RECUPERACION_CUENTA_INACTIVA,
    RECUPERACION_LIMITE,
    RECUPERACION_EXITOSA,
    RECUPERACION_CODIGO_INVALIDO,
    // Cada intento de registrar un negocio, salga bien o mal: es lo que cuenta el tope por origen. Igual que
    // RECUPERACION_*, ningún informe debe leerlo como un ingreso.
    REGISTRO_INTENTO
}
