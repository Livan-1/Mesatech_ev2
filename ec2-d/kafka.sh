#!/usr/bin/env bash
# Atajo para ejecutar las herramientas de Kafka dentro del contenedor.
# Uso: ./kafka.sh kafka-topics.sh --list
set -euo pipefail
cd "$(dirname "$0")"
tool="$1"; shift
docker compose exec -T kafka "/opt/kafka/bin/$tool" --bootstrap-server localhost:9092 "$@"
