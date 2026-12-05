#!/usr/bin/env bash
# Prueba de consumer lag: crea N solicitudes reales en ms-solicitudes (cada una publica su evento).
# Ejecutar en EC2 B.  Uso: ./generar-lote.sh 300 C1
set -euo pipefail
cantidad="${1:-300}"; etiqueta="${2:-LOTE}"
curl -s -X POST "http://localhost:8081/v1/solicitudes/lote?cantidad=${cantidad}&etiqueta=${etiqueta}" | python3 -m json.tool
