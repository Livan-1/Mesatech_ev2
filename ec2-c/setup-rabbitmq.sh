#!/usr/bin/env bash
# Crea vhost, usuarios con minimo privilegio, exchange, cola y binding de la EP2
# usando la API HTTP de administracion. Se puede ejecutar varias veces sin duplicar nada.
# Uso (en EC2 C, carpeta ec2-c):  ./setup-rabbitmq.sh
set -euo pipefail
cd "$(dirname "$0")"
set -a; source .env; set +a

API="http://localhost:15672/api"
AUTH="$RABBITMQ_ADMIN_USER:$RABBITMQ_ADMIN_PASS"

echo "Esperando a RabbitMQ..."
for i in $(seq 1 60); do
  if curl -s -o /dev/null -w '%{http_code}' -u "$AUTH" "$API/overview" | grep -q 200; then break; fi
  sleep 2
done

put() {  # put <ruta> <json>
  code=$(curl -s -o /tmp/rmq.out -w '%{http_code}' -u "$AUTH" -X PUT -H 'content-type: application/json' "$API/$1" -d "$2")
  echo "PUT $1 -> $code"
  [[ "$code" =~ ^2 ]] || { cat /tmp/rmq.out; exit 1; }
}

put "vhosts/mesatech" '{}'
put "users/pub_catalogo" "{\"password\":\"$RABBIT_PUB_PASS\",\"tags\":\"\"}"
put "users/sub_solicitudes" "{\"password\":\"$RABBIT_SUB_PASS\",\"tags\":\"\"}"
put "permissions/mesatech/pub_catalogo" '{"configure":"^$","write":"^catalogo\\.exchange$","read":"^$"}'
put "permissions/mesatech/sub_solicitudes" '{"configure":"^$","write":"^$","read":"^solicitudes\\.catalogo\\.queue$"}'
put "exchanges/mesatech/catalogo.exchange" '{"type":"direct","durable":true,"auto_delete":false,"internal":false}'
put "queues/mesatech/solicitudes.catalogo.queue" '{"durable":true,"auto_delete":false,"arguments":{"x-queue-type":"classic"}}'

code=$(curl -s -o /dev/null -w '%{http_code}' -u "$AUTH" -X POST -H 'content-type: application/json' \
  "$API/bindings/mesatech/e/catalogo.exchange/q/solicitudes.catalogo.queue" -d '{"routing_key":"categoria.creada"}')
echo "POST binding categoria.creada -> $code"

echo
echo "Listo. Verificacion:"
docker compose exec -T rabbitmq rabbitmqctl list_permissions -p mesatech
docker compose exec -T rabbitmq rabbitmqctl list_bindings -p mesatech source_name destination_name routing_key
