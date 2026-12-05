package cl.duoc.api_cloud_native.seguimiento;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * Topico mesatech.solicitud.estado · key = solicitudId.
 * Misma key que solicitud.creada: todos los eventos de una solicitud quedan en la misma
 * particion de su topico y se procesan en orden.
 */
public record SolicitudEstadoCambiadoEvent(

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = ContratoEventos.UUID, message = "debe ser un UUID")
        String eventId,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^SOLICITUD_ESTADO_CAMBIADO$", message = "debe ser SOLICITUD_ESTADO_CAMBIADO")
        String tipoEvento,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = ContratoEventos.INSTANTE_UTC, message = "debe ser un instante ISO-8601 en UTC (terminado en Z)")
        String ocurridoEn,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser un id mayor que 0")
        Long solicitudId,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = ContratoEventos.ESTADO, message = "debe ser CREADA, EN_PROCESO, RESUELTA o CERRADA")
        String estadoAnterior,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = ContratoEventos.ESTADO, message = "debe ser CREADA, EN_PROCESO, RESUELTA o CERRADA")
        String estadoNuevo
) {

    /** Un cambio de estado debe cambiar algo. */
    @JsonIgnore
    @AssertTrue(message = "estadoNuevo debe ser distinto de estadoAnterior")
    public boolean isCambioReal() {
        return estadoAnterior == null || estadoNuevo == null || !estadoAnterior.equals(estadoNuevo);
    }
}
