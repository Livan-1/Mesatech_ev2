package cl.duoc.api_cloud_native.seguimiento;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;

/**
 * Regla 2 · Una solicitud cambia de estado:
 * pasa a RESUELTA o CERRADA -> SALE_DE_ATENCION; otro cambio valido -> CONTINUA_EN_SEGUIMIENTO.
 * Se guardan el estado anterior y el nuevo.
 */
@Service
public class SeguimientoService {

    public static final String SALE = "SALE_DE_ATENCION";
    public static final String CONTINUA = "CONTINUA_EN_SEGUIMIENTO";
    private static final Set<String> FINALES = Set.of("RESUELTA", "CERRADA");

    private final SeguimientoEstadoRepository repository;

    public SeguimientoService(SeguimientoEstadoRepository repository) {
        this.repository = repository;
    }

    static String decidir(String estadoNuevo) {
        return FINALES.contains(estadoNuevo) ? SALE : CONTINUA;
    }

    @Transactional
    public ResultadoRegla procesar(SolicitudEstadoCambiadoEvent evento, int particion, long offset) {
        if (repository.existsByEventId(evento.eventId())) {
            return ResultadoRegla.duplicado();
        }
        String decision = decidir(evento.estadoNuevo());

        SeguimientoEstado fila = new SeguimientoEstado();
        fila.setEventId(evento.eventId());
        fila.setSolicitudId(evento.solicitudId());
        fila.setEstadoAnterior(evento.estadoAnterior());
        fila.setEstadoNuevo(evento.estadoNuevo());
        fila.setResultado(decision);
        fila.setOcurridoEn(Instant.parse(evento.ocurridoEn()));
        fila.setProcesadoEn(Instant.now());
        fila.setParticion(particion);
        fila.setOffsetKafka(offset);
        SeguimientoEstado guardada = repository.save(fila);

        return new ResultadoRegla(decision, true, guardada.getId());
    }
}
