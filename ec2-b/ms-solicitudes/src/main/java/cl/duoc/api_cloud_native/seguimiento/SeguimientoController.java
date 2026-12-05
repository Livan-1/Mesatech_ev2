package cl.duoc.api_cloud_native.seguimiento;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Consulta interna de los resultados de seguimiento de una solicitud (para el operador). */
@RestController
@RequestMapping("/v1/seguimiento")
public class SeguimientoController {

    private final AtencionSolicitudRepository atencion;
    private final SeguimientoEstadoRepository seguimiento;

    public SeguimientoController(AtencionSolicitudRepository atencion, SeguimientoEstadoRepository seguimiento) {
        this.atencion = atencion;
        this.seguimiento = seguimiento;
    }

    @GetMapping("/{solicitudId}")
    public Map<String, Object> porSolicitud(@PathVariable Long solicitudId) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("solicitudId", solicitudId);
        r.put("atencion", atencion.findBySolicitudIdOrderByIdAsc(solicitudId));
        r.put("historialEstados", seguimiento.findBySolicitudIdOrderByIdAsc(solicitudId));
        return r;
    }

    @GetMapping("/atencion")
    public Object todasLasAtenciones() {
        return atencion.findAll();
    }
}
