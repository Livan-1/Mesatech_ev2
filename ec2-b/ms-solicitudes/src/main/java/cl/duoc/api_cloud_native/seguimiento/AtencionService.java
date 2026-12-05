package cl.duoc.api_cloud_native.seguimiento;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

/**
 * Regla 1 · Se crea una solicitud:
 * prioridad ALTA -> atencion PREFERENTE; cualquier otra prioridad valida -> NORMAL.
 * La comparacion ignora mayusculas y espacios externos.
 */
@Service
public class AtencionService {

    public static final String PREFERENTE = "PREFERENTE";
    public static final String NORMAL = "NORMAL";

    private final AtencionSolicitudRepository repository;

    public AtencionService(AtencionSolicitudRepository repository) {
        this.repository = repository;
    }

    static String decidir(String prioridad) {
        return "ALTA".equals(prioridad.trim().toUpperCase(Locale.ROOT)) ? PREFERENTE : NORMAL;
    }

    @Transactional
    public ResultadoRegla procesar(SolicitudCreadaEvent evento, int particion, long offset) {
        if (repository.existsByEventId(evento.eventId())) {
            return ResultadoRegla.duplicado();
        }
        String decision = decidir(evento.prioridad());

        AtencionSolicitud fila = new AtencionSolicitud();
        fila.setEventId(evento.eventId());
        fila.setSolicitudId(evento.solicitudId());
        fila.setPrioridad(evento.prioridad().trim());
        fila.setTipoAtencion(decision);
        fila.setOcurridoEn(Instant.parse(evento.ocurridoEn()));
        fila.setProcesadoEn(Instant.now());
        fila.setParticion(particion);
        fila.setOffsetKafka(offset);
        AtencionSolicitud guardada = repository.save(fila);

        return new ResultadoRegla(decision, true, guardada.getId());
    }
}
