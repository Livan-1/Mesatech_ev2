#!/usr/bin/env bash
# Copia el log operativo del contenedor a la carpeta actual.
# En EC2 A:  ./exportar-logs.sh ms-catalogo     En EC2 B:  ./exportar-logs.sh ms-solicitudes
set -euo pipefail
servicio="$1"
salida="operacion-${servicio}.jsonl"
docker exec "$servicio" cat /app/logs/operacion.jsonl > "$salida"
echo "$(wc -l < "$salida") registros -> $salida"
