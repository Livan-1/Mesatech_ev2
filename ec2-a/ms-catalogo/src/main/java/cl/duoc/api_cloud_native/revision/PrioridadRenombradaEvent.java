package cl.duoc.api_cloud_native.revision;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Topico mesatech.prioridad.renombrada · key = prioridadId.
 * Lo origina ms-catalogo cuando el administrador cambia el nombre de una prioridad.
 */
public record PrioridadRenombradaEvent(

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                message = "debe ser un UUID")
        String eventId,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^PRIORIDAD_RENOMBRADA$", message = "debe ser PRIORIDAD_RENOMBRADA")
        String tipoEvento,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,9})?Z$",
                message = "debe ser un instante ISO-8601 en UTC (terminado en Z)")
        String ocurridoEn,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser un id mayor que 0")
        Long prioridadId,

        @NotBlank(message = "es obligatorio")
        @Size(max = 50, message = "admite hasta 50 caracteres")
        @Pattern(regexp = "^[\\p{L}0-9 _-]+$", message = "solo admite letras, digitos, espacios, guion y guion bajo")
        String nombreAnterior,

        @NotBlank(message = "es obligatorio")
        @Size(max = 50, message = "admite hasta 50 caracteres")
        @Pattern(regexp = "^[\\p{L}0-9 _-]+$", message = "solo admite letras, digitos, espacios, guion y guion bajo")
        String nombreNuevo
) {
}
