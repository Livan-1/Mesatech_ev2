#!/usr/bin/env bash
# Muestra offsets, lag y la asignacion real de particiones a miembros de cada grupo.
set -euo pipefail
cd "$(dirname "$0")"
for g in $(grep -v '^#' grupos.conf | awk '{print $1}'); do
  echo "================ $g  ($(date -u +%FT%TZ))"
  ./kafka.sh kafka-consumer-groups.sh --describe --group "$g" 2>/dev/null
  echo "---- miembros y particiones asignadas"
  ./kafka.sh kafka-consumer-groups.sh --describe --group "$g" --members --verbose 2>/dev/null
  echo
done
