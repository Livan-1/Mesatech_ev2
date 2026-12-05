package cl.duoc.api_cloud_native.controller;

import cl.duoc.api_cloud_native.entity.Solicitud;
import cl.duoc.api_cloud_native.kafka.EventoPublisher;
import cl.duoc.api_cloud_native.repository.CategoriaLocalRepository;
import cl.duoc.api_cloud_native.repository.SolicitudRepository;
import cl.duoc.api_cloud_native.seguimiento.SolicitudCreadaEvent;
import cl.duoc.api_cloud_native.seguimiento.SolicitudEstadoCambiadoEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/v1/solicitudes")
public class SolicitudController {

    private static final Set<String> ESTADOS = Set.of("CREADA", "EN_PROCESO", "RESUELTA", "CERRADA");

    @Autowired
    private SolicitudRepository solicitudRepository;

    @Autowired
    private CategoriaLocalRepository categoriaLocalRepository;

    @Autowired
    private EventoPublisher publisher;

    @Value("${mesatech.kafka.topic.creada}")
    private String topicoCreada;

    @Value("${mesatech.kafka.topic.estado}")
    private String topicoEstado;

    // 1. Crear solicitud (POST /v1/solicitudes)
    @PostMapping
    public ResponseEntity<?> crearSolicitud(@RequestBody Solicitud solicitud) {
        // EP2: solo se aceptan categorias que ya llegaron por RabbitMQ a la copia local
        if (solicitud.getCategoria() == null || !categoriaLocalRepository.existsByNombre(solicitud.getCategoria())) {
            return error(HttpStatus.BAD_REQUEST, "La categoría aún no está disponible en Solicitudes");
        }
        if (solicitud.getPrioridad() == null || solicitud.getPrioridad().isBlank()) {
            return error(HttpStatus.BAD_REQUEST, "La prioridad es obligatoria");
        }
        solicitud.setEstado("CREADA");
        Solicitud nueva = solicitudRepository.save(solicitud);

        // EP3: la operacion de negocio origina el evento (key = id de la solicitud)
        publicarCreada(nueva);
        return ResponseEntity.status(HttpStatus.CREATED).body(nueva);
    }

    // 2. Listar todas las solicitudes (GET /v1/solicitudes)
    @GetMapping
    public List<Solicitud> listarTodas() {
        return solicitudRepository.findAll();
    }

    // 3. Listar solicitudes del usuario autenticado (GET /v1/solicitudes/mias?usuario=correo)
    @GetMapping("/mias")
    public List<Solicitud> listarPorUsuario(@RequestParam String usuario) {
        return solicitudRepository.findByUsuarioSolicitante(usuario);
    }

    // 4. Actualizar estado respetando las reglas de negocio (PUT /v1/solicitudes/{id}/estado)
    @PutMapping("/{id}/estado")
    public ResponseEntity<?> actualizarEstado(@PathVariable Long id, @RequestBody Map<String, String> body) {
        Optional<Solicitud> optSolicitud = solicitudRepository.findById(id);
        if (optSolicitud.isEmpty()) {
            return error(HttpStatus.NOT_FOUND, "Solicitud no encontrada");
        }

        Solicitud solicitud = optSolicitud.get();
        String nuevoEstado = body.get("estado") == null ? "" : body.get("estado").trim().toUpperCase(Locale.ROOT);
        String estadoAnterior = solicitud.getEstado();

        if (!ESTADOS.contains(nuevoEstado)) {
            return error(HttpStatus.BAD_REQUEST, "Estado no válido: use CREADA, EN_PROCESO, RESUELTA o CERRADA");
        }
        if (nuevoEstado.equals(estadoAnterior)) {
            return error(HttpStatus.BAD_REQUEST, "La solicitud ya está en estado " + nuevoEstado);
        }
        if ("CERRADA".equals(estadoAnterior)) {
            return error(HttpStatus.BAD_REQUEST, "Regla de negocio violada: una solicitud CERRADA no cambia de estado");
        }
        // Regla de la EP1: no puede pasar a RESUELTA si antes no esta EN_PROCESO
        if ("RESUELTA".equals(nuevoEstado) && !"EN_PROCESO".equals(estadoAnterior)) {
            return error(HttpStatus.BAD_REQUEST, "Regla de negocio violada: Para marcar como RESUELTA, debe estar previamente EN_PROCESO");
        }

        solicitud.setEstado(nuevoEstado);
        solicitudRepository.save(solicitud);

        // EP3: el cambio de estado origina el evento (misma key que solicitud.creada)
        SolicitudEstadoCambiadoEvent evento = new SolicitudEstadoCambiadoEvent(
                UUID.randomUUID().toString(), "SOLICITUD_ESTADO_CAMBIADO", Instant.now().toString(),
                solicitud.getId(), estadoAnterior, nuevoEstado);
        publisher.publicar(topicoEstado, String.valueOf(solicitud.getId()), evento.eventId(), evento);

        return ResponseEntity.ok(solicitud);
    }

    /**
     * 5. EP3 · Lote para la prueba de consumer lag (uso interno, desde EC2 B).
     * Crea solicitudes reales y cada una publica su evento, igual que desde React.
     * Prioridades rotan ALTA, MEDIA, BAJA. No guarda datos personales.
     * Ej: curl -X POST "http://localhost:8081/v1/solicitudes/lote?cantidad=300&etiqueta=C3"
     */
    @PostMapping("/lote")
    public ResponseEntity<?> crearLote(@RequestParam(defaultValue = "300") int cantidad,
                                       @RequestParam(defaultValue = "LOTE") String etiqueta) {
        if (cantidad < 1 || cantidad > 2000) {
            return error(HttpStatus.BAD_REQUEST, "cantidad debe estar entre 1 y 2000");
        }
        String categoria = categoriaLocalRepository.findAll().stream()
                .map(c -> c.getNombre()).findFirst().orElse(null);
        if (categoria == null) {
            return error(HttpStatus.BAD_REQUEST, "Primero cree una categoría (debe llegar por RabbitMQ)");
        }

        String[] prioridades = {"ALTA", "MEDIA", "BAJA"};
        Map<Integer, Integer> porParticion = new TreeMap<>();
        int confirmados = 0;
        Long primerId = null, ultimoId = null;
        Instant inicio = Instant.now();

        for (int i = 1; i <= cantidad; i++) {
            Solicitud s = new Solicitud();
            s.setTitulo(etiqueta + "-" + i);
            s.setDescripcion("Solicitud generada para la prueba de consumer lag");
            s.setCategoria(categoria);
            s.setPrioridad(prioridades[(i - 1) % 3]);
            s.setUsuarioSolicitante("lote@mesatech.local");
            s.setEstado("CREADA");
            Solicitud nueva = solicitudRepository.save(s);
            if (primerId == null) {
                primerId = nueva.getId();
            }
            ultimoId = nueva.getId();

            EventoPublisher.Envio envio = publicarCreada(nueva);
            if (envio.confirmado()) {
                confirmados++;
                porParticion.merge(envio.particion(), 1, Integer::sum);
            }
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("etiqueta", etiqueta);
        r.put("cantidad", cantidad);
        r.put("eventosConfirmados", confirmados);
        r.put("eventosPorParticion", porParticion);
        r.put("solicitudIdDesde", primerId);
        r.put("solicitudIdHasta", ultimoId);
        r.put("inicioUtc", inicio.toString());
        r.put("finUtc", Instant.now().toString());
        return ResponseEntity.status(HttpStatus.CREATED).body(r);
    }

    private EventoPublisher.Envio publicarCreada(Solicitud s) {
        SolicitudCreadaEvent evento = new SolicitudCreadaEvent(
                UUID.randomUUID().toString(), "SOLICITUD_CREADA", Instant.now().toString(),
                s.getId(), s.getCategoria(), s.getPrioridad(), s.getEstado());
        return publisher.publicar(topicoCreada, String.valueOf(s.getId()), evento.eventId(), evento);
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, String mensaje) {
        Map<String, String> e = new HashMap<>();
        e.put("error", mensaje);
        return ResponseEntity.status(status).body(e);
    }
}
