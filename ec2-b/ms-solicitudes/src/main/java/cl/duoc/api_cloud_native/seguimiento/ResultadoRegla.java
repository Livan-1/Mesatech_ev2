package cl.duoc.api_cloud_native.seguimiento;

/** Decision tomada por un service y si produjo una escritura en RDS. */
public record ResultadoRegla(String decision, boolean escrito, Long filaId) {

    public static ResultadoRegla duplicado() {
        return new ResultadoRegla("DUPLICADO_SIN_EFECTO", false, null);
    }
}
