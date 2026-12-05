package cl.duoc.api_cloud_native.seguimiento;

import jakarta.persistence.*;
import java.time.Instant;

/** Resultado de la regla de atencion (topico solicitud.creada). Tabla en rds-solicitudes. */
@Entity
@Table(name = "atencion_solicitud")
public class AtencionSolicitud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 36)
    private String eventId;

    @Column(name = "solicitud_id", nullable = false)
    private Long solicitudId;

    @Column(nullable = false, length = 50)
    private String prioridad;

    /** PREFERENTE (prioridad ALTA) o NORMAL. */
    @Column(name = "tipo_atencion", nullable = false, length = 20)
    private String tipoAtencion;

    @Column(name = "ocurrido_en", nullable = false)
    private Instant ocurridoEn;

    @Column(name = "procesado_en", nullable = false)
    private Instant procesadoEn;

    @Column(nullable = false)
    private Integer particion;

    @Column(name = "offset_kafka", nullable = false)
    private Long offsetKafka;

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public Long getSolicitudId() { return solicitudId; }
    public void setSolicitudId(Long solicitudId) { this.solicitudId = solicitudId; }
    public String getPrioridad() { return prioridad; }
    public void setPrioridad(String prioridad) { this.prioridad = prioridad; }
    public String getTipoAtencion() { return tipoAtencion; }
    public void setTipoAtencion(String tipoAtencion) { this.tipoAtencion = tipoAtencion; }
    public Instant getOcurridoEn() { return ocurridoEn; }
    public void setOcurridoEn(Instant ocurridoEn) { this.ocurridoEn = ocurridoEn; }
    public Instant getProcesadoEn() { return procesadoEn; }
    public void setProcesadoEn(Instant procesadoEn) { this.procesadoEn = procesadoEn; }
    public Integer getParticion() { return particion; }
    public void setParticion(Integer particion) { this.particion = particion; }
    public Long getOffsetKafka() { return offsetKafka; }
    public void setOffsetKafka(Long offsetKafka) { this.offsetKafka = offsetKafka; }
}
