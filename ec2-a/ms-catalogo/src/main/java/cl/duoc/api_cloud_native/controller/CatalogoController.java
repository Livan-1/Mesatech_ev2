package cl.duoc.api_cloud_native.controller;

import cl.duoc.api_cloud_native.Repository.ItemCatalogoRepository;
import cl.duoc.api_cloud_native.entity.ItemCatalogo;
import cl.duoc.api_cloud_native.kafka.EventoPublisher;
import cl.duoc.api_cloud_native.messaging.CategoriaEventPublisher;
import cl.duoc.api_cloud_native.revision.PrioridadRenombradaEvent;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/catalogo")
public class CatalogoController {

    private static final Logger log = LoggerFactory.getLogger(CatalogoController.class);

    private final ItemCatalogoRepository catalogoRepository;
    private final CategoriaEventPublisher publisher;
    private final EventoPublisher kafkaPublisher;

    @Value("${mesatech.kafka.topic.prioridad}")
    private String topicoPrioridad;

    public CatalogoController(ItemCatalogoRepository catalogoRepository, CategoriaEventPublisher publisher,
                              EventoPublisher kafkaPublisher) {
        this.catalogoRepository = catalogoRepository;
        this.publisher = publisher;
        this.kafkaPublisher = kafkaPublisher;
    }

    @GetMapping
    public List<ItemCatalogo> listarTodo() {
        return catalogoRepository.findAll();
    }

    @GetMapping("/tipo/{tipo}")
    public List<ItemCatalogo> listarPorTipo(@PathVariable String tipo) {
        return catalogoRepository.findByTipo(tipo.toUpperCase());
    }

    /**
     * EP2: guarda en RDS Catalogo y, si es una CATEGORIA, publica el evento.
     * Sin @Transactional a proposito: guardar y publicar son operaciones separadas (ver P7).
     */
    @PostMapping
    public ResponseEntity<?> agregarItem(@RequestBody ItemCatalogo item) {
        if (item.getNombre() == null || item.getNombre().isBlank() || item.getTipo() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "nombre y tipo son obligatorios"));
        }
        item.setNombre(item.getNombre().trim());
        item.setTipo(item.getTipo().toUpperCase());

        ItemCatalogo guardado = catalogoRepository.save(item);
        log.info("[RDS CATALOGO] Item guardado id={} nombre={} tipo={}",
                guardado.getId(), guardado.getNombre(), guardado.getTipo());

        Map<String, Object> respuesta = new HashMap<>();
        respuesta.put("id", guardado.getId());
        respuesta.put("nombre", guardado.getNombre());
        respuesta.put("tipo", guardado.getTipo());

        if ("CATEGORIA".equals(guardado.getTipo())) {
            // Si falla, PublicacionErrorHandler responde 503 indicando que el registro quedo guardado
            String eventId = publisher.publicarCategoriaCreada(guardado.getId(), guardado.getNombre());
            respuesta.put("eventId", eventId);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    // Version 2 (EP1): catalogo extendido con metadatos
    @GetMapping("/v2/catalogo")
    public ResponseEntity<?> obtenerCatalogoV2() {
        Map<String, Object> response = new HashMap<>();
        response.put("version", "v2.0");
        response.put("fechaConsulta", java.time.LocalDateTime.now().toString());
        response.put("items", catalogoRepository.findAll());
        return ResponseEntity.ok(response);
    }

    /**
     * EP3 · Cambiar el nombre de una prioridad (PUT /v1/catalogo/{id}).
     * Guarda en rds-catalogo y origina el evento PRIORIDAD_RENOMBRADA (key = id de la prioridad).
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> renombrar(@PathVariable Long id, @RequestBody Map<String, String> body) {
        ItemCatalogo item = catalogoRepository.findById(id).orElse(null);
        if (item == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Ítem no encontrado"));
        }
        if (!"PRIORIDAD".equals(item.getTipo())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Solo se pueden renombrar prioridades"));
        }
        String nuevo = body.get("nombre");
        if (nuevo == null || nuevo.isBlank() || nuevo.length() > 50) {
            return ResponseEntity.badRequest().body(Map.of("error", "El nombre es obligatorio (máximo 50 caracteres)"));
        }
        String anterior = item.getNombre();
        if (anterior.equals(nuevo)) {
            return ResponseEntity.badRequest().body(Map.of("error", "El nombre no cambió"));
        }

        item.setNombre(nuevo);
        catalogoRepository.save(item);
        log.info("[RDS CATALOGO] Prioridad renombrada id={} '{}' -> '{}'", id, anterior, nuevo);

        PrioridadRenombradaEvent evento = new PrioridadRenombradaEvent(
                UUID.randomUUID().toString(), "PRIORIDAD_RENOMBRADA", Instant.now().toString(),
                id, anterior, nuevo);
        EventoPublisher.Envio envio = kafkaPublisher.publicar(topicoPrioridad, String.valueOf(id), evento.eventId(), evento);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("nombreAnterior", anterior);
        r.put("nombre", nuevo);
        r.put("eventId", evento.eventId());
        r.put("eventoConfirmado", envio.confirmado());
        r.put("particion", envio.particion());
        r.put("offset", envio.offset());
        return ResponseEntity.ok(r);
    }
}
