package cl.duoc.api_cloud_native.seguimiento;

import jakarta.persistence.*;
import java.time.Instant;

/** Historial de cambios de estado (topico solicitud.estado). Tabla en rds-solicitudes. */
@Entity
@Table(name = "seguimiento_estado")
public class SeguimientoEstado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 36)
    private String eventId;

    @Column(name = "solicitud_id", nullable = false)
    private Long solicitudId;

    @Column(name = "estado_anterior", nullable = false, length = 20)
    private String estadoAnterior;

    @Column(name = "estado_nuevo", nullable = false, length = 20)
    private String estadoNuevo;

    /** SALE_DE_ATENCION (RESUELTA o CERRADA) o CONTINUA_EN_SEGUIMIENTO. */
    @Column(nullable = false, length = 30)
    private String resultado;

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
    public String getEstadoAnterior() { return estadoAnterior; }
    public void setEstadoAnterior(String estadoAnterior) { this.estadoAnterior = estadoAnterior; }
    public String getEstadoNuevo() { return estadoNuevo; }
    public void setEstadoNuevo(String estadoNuevo) { this.estadoNuevo = estadoNuevo; }
    public String getResultado() { return resultado; }
    public void setResultado(String resultado) { this.resultado = resultado; }
    public Instant getOcurridoEn() { return ocurridoEn; }
    public void setOcurridoEn(Instant ocurridoEn) { this.ocurridoEn = ocurridoEn; }
    public Instant getProcesadoEn() { return procesadoEn; }
    public void setProcesadoEn(Instant procesadoEn) { this.procesadoEn = procesadoEn; }
    public Integer getParticion() { return particion; }
    public void setParticion(Integer particion) { this.particion = particion; }
    public Long getOffsetKafka() { return offsetKafka; }
    public void setOffsetKafka(Long offsetKafka) { this.offsetKafka = offsetKafka; }
}
