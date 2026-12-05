#!/usr/bin/env bash
# Muestra key, particion y offset de los mensajes de un topico (para demostrar afinidad de key y orden).
# Uso: ./ver-particion.sh mesatech.solicitud.estado [key-a-filtrar]
set -euo pipefail
cd "$(dirname "$0")"
topico="$1"; filtro="${2:-}"
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic "$topico" --from-beginning --timeout-ms 5000 \
  --property print.key=true --property print.partition=true --property print.offset=true \
  --property print.timestamp=true 2>/dev/null | { if [ -n "$filtro" ]; then grep -E "[[:space:]]${filtro}[[:space:]]" || true; else cat; fi; }
