package cl.duoc.api_cloud_native.revision;

import jakarta.persistence.*;
import java.time.Instant;

/** Resultado de la regla de renombre de prioridad. Tabla en rds-catalogo. */
@Entity
@Table(name = "revision_prioridad")
public class RevisionPrioridad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 36)
    private String eventId;

    @Column(name = "prioridad_id", nullable = false)
    private Long prioridadId;

    @Column(name = "nombre_anterior", nullable = false, length = 50)
    private String nombreAnterior;

    @Column(name = "nombre_nuevo", nullable = false, length = 50)
    private String nombreNuevo;

    /** REQUIERE_REVISION o CORRECCION_FORMATO. */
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
    public Long getPrioridadId() { return prioridadId; }
    public void setPrioridadId(Long prioridadId) { this.prioridadId = prioridadId; }
    public String getNombreAnterior() { return nombreAnterior; }
    public void setNombreAnterior(String nombreAnterior) { this.nombreAnterior = nombreAnterior; }
    public String getNombreNuevo() { return nombreNuevo; }
    public void setNombreNuevo(String nombreNuevo) { this.nombreNuevo = nombreNuevo; }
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
