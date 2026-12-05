package cl.duoc.api_cloud_native.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Log operativo para produccion: una linea JSON por envio o consumo,
 * escrita en logs/operacion.jsonl (ver logback-spring.xml).
 * Nunca registra tokens, contrasenas, correos, titulos ni descripciones.
 */
@Component
public class OperacionLogger {

    private static final Logger OP = LoggerFactory.getLogger("OPERACION");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Value("${spring.application.name}")
    private String servicio;

    public void produccion(String nivel, String topico, String key, String eventId,
                           Integer particion, Long offset, String resultado, String detalle) {
        Map<String, Object> l = base(nivel, "PRODUCCION");
        l.put("grupo", null);
        l.put("topico", topico);
        l.put("particion", particion);
        l.put("offset", offset);
        l.put("key", key);
        l.put("eventId", eventId);
        l.put("resultado", resultado);
        l.put("detalle", detalle);
        escribir(nivel, l);
    }

    public void consumo(String nivel, String grupo, ConsumerRecordMetadata meta, String key,
                        String eventId, String resultado, String detalle) {
        Map<String, Object> l = base(nivel, "CONSUMO");
        l.put("grupo", grupo);
        l.put("topico", meta.topic());
        l.put("particion", meta.partition());
        l.put("offset", meta.offset());
        l.put("key", key);
        l.put("eventId", eventId);
        l.put("resultado", resultado);
        l.put("detalle", detalle);
        escribir(nivel, l);
    }

    /** Para errores donde no hay DTO (JSON mal formado, fallos agotados). */
    public void consumoRegistro(String nivel, String grupo, ConsumerRecord<?, ?> r, String resultado, String detalle) {
        Map<String, Object> l = base(nivel, "CONSUMO");
        l.put("grupo", grupo);
        l.put("topico", r.topic());
        l.put("particion", r.partition());
        l.put("offset", r.offset());
        l.put("key", r.key() == null ? null : String.valueOf(r.key()));
        l.put("eventId", null);
        l.put("resultado", resultado);
        l.put("detalle", detalle);
        escribir(nivel, l);
    }

    private Map<String, Object> base(String nivel, String tipo) {
        Map<String, Object> l = new LinkedHashMap<>();
        l.put("fechaUtc", Instant.now().toString());
        l.put("nivel", nivel);
        l.put("servicio", servicio);
        l.put("tipo", tipo);
        return l;
    }

    private void escribir(String nivel, Map<String, Object> linea) {
        String json = MAPPER.writeValueAsString(linea);
        switch (nivel) {
            case "ERROR" -> OP.error(json);
            case "WARN" -> OP.warn(json);
            default -> OP.info(json);
        }
    }
}
