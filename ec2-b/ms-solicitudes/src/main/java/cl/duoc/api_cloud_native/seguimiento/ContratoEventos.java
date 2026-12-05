package cl.duoc.api_cloud_native.seguimiento;

/** Expresiones comunes de validacion de los contratos de eventos. */
public final class ContratoEventos {

    private ContratoEventos() {
    }

    /** UUID v1-v8 en formato canonico (8-4-4-4-12, hexadecimal). */
    public static final String UUID = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

    /** Instante ISO-8601 en UTC, con o sin fraccion de segundo: 2026-12-05T14:32:05.123Z */
    public static final String INSTANTE_UTC = "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,9})?Z$";

    /** Estados de negocio de una solicitud. */
    public static final String ESTADO = "^(CREADA|EN_PROCESO|RESUELTA|CERRADA)$";

    /** Nombre de prioridad: letras (con tildes), digitos, espacios, guion y guion bajo. */
    public static final String NOMBRE_PRIORIDAD = "^[\\p{L}0-9 _-]+$";
}
