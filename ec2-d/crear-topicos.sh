#!/usr/bin/env bash
# Crea los 4 topicos con exactamente 3 particiones y factor de replicacion 1 (un broker).
set -euo pipefail
cd "$(dirname "$0")"
grep -v '^#' topicos.conf | while read -r topico particiones _; do
  [ -z "$topico" ] && continue
  ./kafka.sh kafka-topics.sh --create --if-not-exists --topic "$topico" \
            --partitions "$particiones" --replication-factor 1 < /dev/null
done
echo
./kafka.sh kafka-topics.sh --describe --topic 'mesatech\..*' 2>/dev/null || \
  for t in $(grep -v '^#' topicos.conf | awk '{print $1}'); do ./kafka.sh kafka-topics.sh --describe --topic "$t"; done
