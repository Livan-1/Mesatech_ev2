package cl.duoc.api_cloud_native.revision;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Consulta interna de revisiones de prioridades (para el responsable del catalogo). */
@RestController
@RequestMapping("/v1/revisiones-prioridad")
public class RevisionPrioridadController {

    private final RevisionPrioridadRepository repository;

    public RevisionPrioridadController(RevisionPrioridadRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<RevisionPrioridad> listar() {
        return repository.findAll();
    }
}
