package cl.duoc.api_cloud_native.revision;

import cl.duoc.api_cloud_native.kafka.OperacionLogger;
import cl.duoc.api_cloud_native.kafka.RechazoService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.Set;

/** Consumidor de ms-catalogo · grupo mesatech-catalogo-revision <- mesatech.prioridad.renombrada */
@Component
public class RevisionPrioridadListener {

    public static final String GRUPO = "mesatech-catalogo-revision";

    private final Validator validator;
    private final RevisionPrioridadService service;
    private final RechazoService rechazos;
    private final OperacionLogger operacion;

    public RevisionPrioridadListener(Validator validator, RevisionPrioridadService service,
                                     RechazoService rechazos, OperacionLogger operacion) {
        this.validator = validator;
        this.service = service;
        this.rechazos = rechazos;
        this.operacion = operacion;
    }

    @KafkaListener(id = "revision-prioridad",
            topics = "${mesatech.kafka.topic.prioridad}",
            groupId = GRUPO,
            concurrency = "${mesatech.kafka.concurrencia.prioridad:3}")
    public void prioridadRenombrada(@Payload PrioridadRenombradaEvent evento,
                                    @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                                    ConsumerRecordMetadata meta) {
        Set<ConstraintViolation<PrioridadRenombradaEvent>> violaciones = validator.validate(evento);
        if (!violaciones.isEmpty()) {
            rechazos.rechazar(GRUPO, meta, key, evento.eventId(), violaciones, evento);
            return;
        }
        RevisionPrioridadService.Resultado r = service.procesar(evento, meta.partition(), meta.offset());
        operacion.consumo(r.escrito() ? "INFO" : "WARN", GRUPO, meta, key, evento.eventId(),
                r.escrito() ? "EXITO" : r.decision(),
                "decision=" + r.decision() + "; prioridadId=" + evento.prioridadId()
                        + "; '" + evento.nombreAnterior() + "'->'" + evento.nombreNuevo() + "'"
                        + (r.escrito() ? "; tabla=revision_prioridad; filaId=" + r.filaId() : ""));
    }
}
