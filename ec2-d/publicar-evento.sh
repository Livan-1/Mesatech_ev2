#!/usr/bin/env bash
# Publica un archivo JSON de ../eventos en un topico, con la key indicada.
# Uso:  ./publicar-evento.sh <topico> <key> <archivo.json> [--nuevo-id]
#  --nuevo-id  reemplaza eventId por un UUID nuevo (para repetir la prueba sin que sea duplicado).
set -euo pipefail
cd "$(dirname "$0")"
topico="$1"; key="$2"; archivo="$3"; nuevo="${4:-}"
json=$(python3 - "$archivo" "$nuevo" <<'PY'
import json, sys, uuid
d = json.load(open(sys.argv[1], encoding="utf-8"))
if sys.argv[2] == "--nuevo-id":
    d["eventId"] = str(uuid.uuid4())
print(json.dumps(d, ensure_ascii=False, separators=(",", ":")))
PY
)
echo "Topico: $topico | key: $key"
echo "Valor : $json"
printf '%s|%s\n' "$key" "$json" | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server localhost:9092 --topic "$topico" \
  --property parse.key=true --property key.separator='|' --producer-property acks=all
echo "Publicado."
