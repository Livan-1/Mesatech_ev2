package cl.duoc.api_cloud_native.revision;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

/**
 * Regla 3 · Cambia el nombre de una prioridad:
 * si al quitar TODOS los espacios y pasar a minusculas ambos nombres son iguales,
 * es CORRECCION_FORMATO ("alta " -> "ALTA", "Muy Alta" -> "muyalta").
 * Cualquier otra diferencia (letras distintas) es REQUIERE_REVISION ("ALTA" -> "URGENTE").
 */
@Service
public class RevisionPrioridadService {

    public static final String REVISION = "REQUIERE_REVISION";
    public static final String FORMATO = "CORRECCION_FORMATO";

    private final RevisionPrioridadRepository repository;

    public RevisionPrioridadService(RevisionPrioridadRepository repository) {
        this.repository = repository;
    }

    static String normalizar(String nombre) {
        return nombre.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    static String decidir(String anterior, String nuevo) {
        return normalizar(anterior).equals(normalizar(nuevo)) ? FORMATO : REVISION;
    }

    public record Resultado(String decision, boolean escrito, Long filaId) {
    }

    @Transactional
    public Resultado procesar(PrioridadRenombradaEvent evento, int particion, long offset) {
        if (repository.existsByEventId(evento.eventId())) {
            return new Resultado("DUPLICADO_SIN_EFECTO", false, null);
        }
        String decision = decidir(evento.nombreAnterior(), evento.nombreNuevo());

        RevisionPrioridad fila = new RevisionPrioridad();
        fila.setEventId(evento.eventId());
        fila.setPrioridadId(evento.prioridadId());
        fila.setNombreAnterior(evento.nombreAnterior());
        fila.setNombreNuevo(evento.nombreNuevo());
        fila.setResultado(decision);
        fila.setOcurridoEn(Instant.parse(evento.ocurridoEn()));
        fila.setProcesadoEn(Instant.now());
        fila.setParticion(particion);
        fila.setOffsetKafka(offset);
        RevisionPrioridad guardada = repository.save(fila);
        return new Resultado(decision, true, guardada.getId());
    }
}
