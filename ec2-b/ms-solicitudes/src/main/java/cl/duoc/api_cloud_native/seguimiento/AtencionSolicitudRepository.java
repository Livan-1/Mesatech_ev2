package cl.duoc.api_cloud_native.seguimiento;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AtencionSolicitudRepository extends JpaRepository<AtencionSolicitud, Long> {

    boolean existsByEventId(String eventId);

    List<AtencionSolicitud> findBySolicitudIdOrderByIdAsc(Long solicitudId);
}
