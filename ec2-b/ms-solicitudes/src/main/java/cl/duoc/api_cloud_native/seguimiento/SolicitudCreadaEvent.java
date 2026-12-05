package cl.duoc.api_cloud_native.seguimiento;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Topico mesatech.solicitud.creada · key = solicitudId.
 * Lo origina ms-solicitudes al guardar una solicitud nueva.
 */
public record SolicitudCreadaEvent(

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = ContratoEventos.UUID, message = "debe ser un UUID")
        String eventId,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^SOLICITUD_CREADA$", message = "debe ser SOLICITUD_CREADA")
        String tipoEvento,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = ContratoEventos.INSTANTE_UTC, message = "debe ser un instante ISO-8601 en UTC (terminado en Z)")
        String ocurridoEn,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser un id mayor que 0")
        Long solicitudId,

        @NotBlank(message = "es obligatoria")
        @Size(max = 100, message = "admite hasta 100 caracteres")
        String categoria,

        @NotBlank(message = "es obligatoria")
        @Size(max = 50, message = "admite hasta 50 caracteres")
        @Pattern(regexp = ContratoEventos.NOMBRE_PRIORIDAD, message = "solo admite letras, digitos, espacios, guion y guion bajo")
        String prioridad,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^CREADA$", message = "una solicitud nueva debe estar CREADA")
        String estado
) {
}
