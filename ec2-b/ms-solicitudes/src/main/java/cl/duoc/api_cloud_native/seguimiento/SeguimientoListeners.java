package cl.duoc.api_cloud_native.seguimiento;

import cl.duoc.api_cloud_native.kafka.OperacionLogger;
import cl.duoc.api_cloud_native.kafka.RechazoService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Consumidores de ms-solicitudes. Cada uno recibe el DTO tipado, lo valida
 * ANTES de aplicar la regla y registra el resultado despues de guardar.
 *
 * Grupos:
 *  - mesatech-solicitudes-atencion     <- mesatech.solicitud.creada
 *  - mesatech-solicitudes-seguimiento  <- mesatech.solicitud.estado
 * Concurrencia por defecto 3: un hilo por particion.
 */
@Component
public class SeguimientoListeners {

    public static final String GRUPO_ATENCION = "mesatech-solicitudes-atencion";
    public static final String GRUPO_SEGUIMIENTO = "mesatech-solicitudes-seguimiento";

    private final Validator validator;
    private final AtencionService atencionService;
    private final SeguimientoService seguimientoService;
    private final RechazoService rechazos;
    private final OperacionLogger operacion;

    /** Demora artificial por evento, solo para reproducir el incidente de consumer lag. */
    @Value("${mesatech.kafka.demora-ms.creada:0}")
    private long demoraCreadaMs;

    public SeguimientoListeners(Validator validator, AtencionService atencionService,
                                SeguimientoService seguimientoService, RechazoService rechazos,
                                OperacionLogger operacion) {
        this.validator = validator;
        this.atencionService = atencionService;
        this.seguimientoService = seguimientoService;
        this.rechazos = rechazos;
        this.operacion = operacion;
    }

    @KafkaListener(id = "atencion-solicitud",
            topics = "${mesatech.kafka.topic.creada}",
            groupId = GRUPO_ATENCION,
            concurrency = "${mesatech.kafka.concurrencia.creada:3}")
    public void solicitudCreada(@Payload SolicitudCreadaEvent evento,
                                @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                                ConsumerRecordMetadata meta) throws InterruptedException {
        if (demoraCreadaMs > 0) {
            Thread.sleep(demoraCreadaMs);
        }
        Set<ConstraintViolation<SolicitudCreadaEvent>> violaciones = validator.validate(evento);
        if (!violaciones.isEmpty()) {
            rechazos.rechazar(GRUPO_ATENCION, meta, key, evento.eventId(), violaciones, evento);
            return;
        }
        ResultadoRegla r = atencionService.procesar(evento, meta.partition(), meta.offset());
        operacion.consumo(r.escrito() ? "INFO" : "WARN", GRUPO_ATENCION, meta, key, evento.eventId(),
                r.escrito() ? "EXITO" : r.decision(),
                "decision=" + r.decision() + "; solicitudId=" + evento.solicitudId()
                        + "; prioridad=" + evento.prioridad()
                        + (r.escrito() ? "; tabla=atencion_solicitud; filaId=" + r.filaId() : ""));
    }

    @KafkaListener(id = "seguimiento-estado",
            topics = "${mesatech.kafka.topic.estado}",
            groupId = GRUPO_SEGUIMIENTO,
            concurrency = "${mesatech.kafka.concurrencia.estado:3}")
    public void estadoCambiado(@Payload SolicitudEstadoCambiadoEvent evento,
                               @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                               ConsumerRecordMetadata meta) {
        Set<ConstraintViolation<SolicitudEstadoCambiadoEvent>> violaciones = validator.validate(evento);
        if (!violaciones.isEmpty()) {
            rechazos.rechazar(GRUPO_SEGUIMIENTO, meta, key, evento.eventId(), violaciones, evento);
            return;
        }
        ResultadoRegla r = seguimientoService.procesar(evento, meta.partition(), meta.offset());
        operacion.consumo(r.escrito() ? "INFO" : "WARN", GRUPO_SEGUIMIENTO, meta, key, evento.eventId(),
                r.escrito() ? "EXITO" : r.decision(),
                "decision=" + r.decision() + "; solicitudId=" + evento.solicitudId()
                        + "; " + evento.estadoAnterior() + "->" + evento.estadoNuevo()
                        + (r.escrito() ? "; tabla=seguimiento_estado; filaId=" + r.filaId() : ""));
    }
}
