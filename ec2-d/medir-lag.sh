#!/usr/bin/env bash
# Registra el lag de un grupo por particion cada N segundos, con hora UTC.
# lag = LOG-END-OFFSET - CURRENT-OFFSET ; total = suma de las 3 particiones.
# Uso: ./medir-lag.sh mesatech-solicitudes-atencion 2 lag-c1.csv
# Se detiene con Ctrl+C. El CSV sirve para el informe (tabla y grafico).
set -uo pipefail
cd "$(dirname "$0")"
grupo="${1:-mesatech-solicitudes-atencion}"
intervalo="${2:-2}"
salida="${3:-lag-$grupo-$(date -u +%Y%m%dT%H%M%SZ).csv}"

echo "fechaUtc,grupo,topico,particion,currentOffset,logEndOffset,lag,consumerId" > "$salida"
echo "Midiendo $grupo cada ${intervalo}s -> $salida (Ctrl+C para terminar)"
while true; do
  ahora=$(date -u +%FT%TZ)
  ./kafka.sh kafka-consumer-groups.sh --describe --group "$grupo" 2>/dev/null | \
  awk -v t="$ahora" -v g="$grupo" -v out="$salida" '
    $1==g && $3 ~ /^[0-9]+$/ {
      cur=($4=="-")?0:$4; lag=($6=="-")?0:$6; total+=lag;
      printf "%s,%s,%s,%s,%s,%s,%s,%s\n", t,g,$2,$3,cur,$5,lag,$7 >> out;
      linea = linea sprintf("  p%s cur=%s end=%s lag=%s", $3, cur, $5, lag);
    }
    END { printf "%s %s |%s | TOTAL=%d\n", t, g, linea, total }'
  sleep "$intervalo"
done
