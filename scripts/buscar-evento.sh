#!/usr/bin/env bash
# Reconstruye un caso: todas las lineas del log operativo con un eventId (envio, consumo y rechazos).
# Uso: ./buscar-evento.sh <eventId> operacion-ms-solicitudes.jsonl [operacion-ms-catalogo.jsonl ...]
set -euo pipefail
id="$1"; shift
grep -h "\"eventId\":\"$id\"" "$@" | python3 -c '
import sys, json
for l in sys.stdin:
    d = json.loads(l)
    print("{fechaUtc} {nivel:5} {servicio:14} {tipo:10} {topico} p{particion} o{offset} key={key} -> {resultado} | {detalle}".format(**d))
'
