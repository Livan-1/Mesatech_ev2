package cl.duoc.api_cloud_native.revision;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RevisionPrioridadRepository extends JpaRepository<RevisionPrioridad, Long> {

    boolean existsByEventId(String eventId);

    List<RevisionPrioridad> findByPrioridadIdOrderByIdAsc(Long prioridadId);
}
