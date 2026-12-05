package cl.duoc.api_cloud_native.kafka;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Productor comun: serializa el DTO a JSON, envia con la key de la entidad
 * y espera la confirmacion del broker (acks=all) hasta 5 segundos.
 * Registra ENVIO_CONFIRMADO con particion y offset, o FALLO_ENVIO.
 */
@Component
public class EventoPublisher {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final OperacionLogger operacion;

    public EventoPublisher(KafkaTemplate<String, String> kafkaTemplate, OperacionLogger operacion) {
        this.kafkaTemplate = kafkaTemplate;
        this.operacion = operacion;
    }

    public record Envio(boolean confirmado, Integer particion, Long offset, String error) {
    }

    public Envio publicar(String topico, String key, String eventId, Object evento) {
        return publicar(topico, key, eventId, evento, Map.of());
    }

    public Envio publicar(String topico, String key, String eventId, Object evento, Map<String, String> headers) {
        try {
            String json = MAPPER.writeValueAsString(evento);
            ProducerRecord<String, String> registro = new ProducerRecord<>(topico, key, json);
            headers.forEach((k, v) -> registro.headers().add(
                    new RecordHeader(k, v.getBytes(StandardCharsets.UTF_8))));

            SendResult<String, String> r = kafkaTemplate.send(registro).get(5, TimeUnit.SECONDS);
            int particion = r.getRecordMetadata().partition();
            long offset = r.getRecordMetadata().offset();
            operacion.produccion("INFO", topico, key, eventId, particion, offset, "ENVIO_CONFIRMADO", null);
            return new Envio(true, particion, offset, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            operacion.produccion("ERROR", topico, key, eventId, null, null, "FALLO_ENVIO", "interrumpido");
            return new Envio(false, null, null, "interrumpido");
        } catch (Exception e) {
            String causa = KafkaConfig.causaRaiz(e);
            operacion.produccion("ERROR", topico, key, eventId, null, null, "FALLO_ENVIO", causa);
            return new Envio(false, null, null, causa);
        }
    }
}
