package cl.duoc.api_cloud_native.seguimiento;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SeguimientoEstadoRepository extends JpaRepository<SeguimientoEstado, Long> {

    boolean existsByEventId(String eventId);

    List<SeguimientoEstado> findBySolicitudIdOrderByIdAsc(Long solicitudId);
}
