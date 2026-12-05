# Contratos JSON de prueba (autoría del equipo)

| Tópico | Key | Válido | Inválido | Regla que infringe el inválido |
| --- | --- | --- | --- | --- |
| `mesatech.solicitud.creada` | `9001` | `solicitud-creada.valido.json` → atención **PREFERENTE** | `solicitud-creada.invalido.json` | `prioridad = "ALTA!!"`: solo letras, dígitos, espacios, guion y guion bajo |
| `mesatech.solicitud.estado` | `9001` | `solicitud-estado.valido.json` → **SALE_DE_ATENCION** | `solicitud-estado.invalido.json` | `estadoNuevo = "ARCHIVADA"`: debe ser CREADA, EN_PROCESO, RESUELTA o CERRADA |
| `mesatech.prioridad.renombrada` | `9101` | `prioridad-renombrada.valido.json` → **CORRECCION_FORMATO** | `prioridad-renombrada.invalido.json` | `nombreNuevo = ""`: es obligatorio |

Los seis archivos son JSON bien formado. Se publican primero el inválido y luego el válido, con la misma key:

```bash
cd ec2-d
./publicar-evento.sh mesatech.solicitud.creada 9001 ../eventos/solicitud-creada.invalido.json
./publicar-evento.sh mesatech.solicitud.creada 9001 ../eventos/solicitud-creada.valido.json
```

Para repetir una prueba sin que el válido quede como duplicado, agregar `--nuevo-id` al final.
