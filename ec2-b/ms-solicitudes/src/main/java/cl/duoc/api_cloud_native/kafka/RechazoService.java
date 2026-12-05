package cl.duoc.api_cloud_native.kafka;

import jakarta.validation.ConstraintViolation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Eventos que no cumplen el contrato: no se aplica la regla ni se escribe en RDS.
 * Se registra cada campo con su motivo y el evento se copia al topico de rechazos,
 * con cabeceras que indican origen y motivo, para que produccion pueda revisarlo.
 */
@Service
public class RechazoService {

    @Value("${mesatech.kafka.topic.rechazos}")
    private String topicoRechazos;

    private final EventoPublisher publisher;
    private final OperacionLogger operacion;

    public RechazoService(EventoPublisher publisher, OperacionLogger operacion) {
        this.publisher = publisher;
        this.operacion = operacion;
    }

    public <T> void rechazar(String grupo, ConsumerRecordMetadata meta, String key, String eventId,
                             Set<ConstraintViolation<T>> violaciones, T evento) {
        String motivo = violaciones.stream()
                .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                .map(v -> v.getPropertyPath() + ": " + v.getMessage()
                        + " (valor=" + recortar(v.getInvalidValue()) + ")")
                .collect(Collectors.joining("; "));

        operacion.consumo("WARN", grupo, meta, key, eventId, "RECHAZADO", motivo);

        publisher.publicar(topicoRechazos, key, eventId, evento, Map.of(
                "x-topico-origen", meta.topic(),
                "x-particion-origen", String.valueOf(meta.partition()),
                "x-offset-origen", String.valueOf(meta.offset()),
                "x-grupo", grupo,
                "x-motivo", motivo));
    }

    private static String recortar(Object valor) {
        if (valor == null) {
            return "null";
        }
        String s = String.valueOf(valor);
        return s.length() > 60 ? s.substring(0, 60) + "..." : s;
    }
}
