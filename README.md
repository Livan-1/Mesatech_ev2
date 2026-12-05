# MesaTech Cloud · EP3 (DSY1107) — Kafka

Continuación de la EP2. Se mantiene todo lo anterior (React + MSAL, API Gateway con JWT, BFF, dos
microservicios con su propio RDS, RabbitMQ) y se agrega **Apache Kafka** en una cuarta instancia (EC2 D)
para registrar tres hechos de negocio, aplicar una regla a cada uno y dejar evidencia operativa.

```
React ─► API Gateway (JWT) ─► BFF (EC2 A :8080) ─► ms-catalogo (EC2 A :8082) ─► rds-catalogo
                                     │                 │  RabbitMQ: CATEGORIA_CREADA (EP2)
                                     │                 ▼
                                     │        RabbitMQ (EC2 C :5672) ──► ms-solicitudes
                                     └────────────────────────────────► ms-solicitudes (EC2 B :8081) ─► rds-solicitudes

Kafka (EC2 D :9092, KRaft, 1 broker)
  mesatech.solicitud.creada      (3 part.)  ms-solicitudes produce ─► ms-solicitudes consume (grupo ...-atencion)
  mesatech.solicitud.estado      (3 part.)  ms-solicitudes produce ─► ms-solicitudes consume (grupo ...-seguimiento)
  mesatech.prioridad.renombrada  (3 part.)  ms-catalogo produce    ─► ms-catalogo consume    (grupo ...-revision)
  mesatech.eventos.rechazados    (3 part.)  auxiliar: inválidos y fallos agotados
```

## Índice

1. [Qué se agregó en la EP3](#1-qué-se-agregó-en-la-ep3)
2. [Tópicos, grupos y contratos](#2-tópicos-grupos-y-contratos)
3. [Reconstruir AWS desde cero](#3-reconstruir-aws-desde-cero)
4. [Desplegar (orden D → C → B → A)](#4-desplegar-orden-d--c--b--a)
5. [Pruebas y evidencias](#5-pruebas-y-evidencias)
6. [Log operativo](#6-log-operativo)
7. [Apagar, retomar y problemas típicos](#7-apagar-retomar-y-problemas-típicos)

## Versiones

| Componente | Versión |
| --- | --- |
| Java | 17 (`maven:3.9.9-eclipse-temurin-17` → `eclipse-temurin:17-jre-alpine`) |
| Spring Boot | 4.1.1 · Spring for Apache Kafka 4 · Spring AMQP 4 · Jackson 3 · Jakarta Validation |
| Apache Kafka | `apache/kafka:3.9.1` en modo KRaft (sin ZooKeeper), EC2 D |
| RabbitMQ | `rabbitmq:4.1-management`, EC2 C |
| MySQL | Amazon RDS for MySQL 8.x |
| React | 19 + MSAL |

## Estructura

```
ec2-a/     BFF + ms-catalogo (compose.yaml, *.env.example)          → se copia a EC2 A
ec2-b/     ms-solicitudes (compose.yaml, solicitudes.env.example)   → se copia a EC2 B
ec2-c/     RabbitMQ: compose.yaml, .env.example, setup-rabbitmq.sh  → se copia a EC2 C
ec2-d/     Kafka: compose.yaml, .env.example, topicos.conf, grupos.conf y scripts → se copia a EC2 D
eventos/   6 JSON (válido e inválido por tópico) + README
scripts/   user-data de las EC2, generar lote, exportar logs, buscar por eventId
sql/       usuarios y tablas de cada RDS (incluye las 3 tablas nuevas)
frontend/  React (botones nuevos: Cerrar solicitud y Renombrar prioridad)
```

---

## 1. Qué se agregó en la EP3

| Hecho | Dónde nace | Regla (consumidor) | Tabla con el resultado |
| --- | --- | --- | --- |
| Se crea una solicitud | `POST /v1/solicitudes` (ms-solicitudes) | prioridad `ALTA` → **PREFERENTE**; otra → **NORMAL** | `atencion_solicitud` (rds-solicitudes) |
| Cambia el estado de una solicitud | `PUT /v1/solicitudes/{id}/estado` | nuevo estado `RESUELTA` o `CERRADA` → **SALE_DE_ATENCION**; otro → **CONTINUA_EN_SEGUIMIENTO**. Guarda estado anterior y nuevo | `seguimiento_estado` (rds-solicitudes) |
| Se renombra una prioridad | `PUT /v1/catalogo/{id}` (ms-catalogo, solo ítems tipo PRIORIDAD) | si solo cambian mayúsculas/espacios → **CORRECCION_FORMATO**; si cambia el texto → **REQUIERE_REVISION** | `revision_prioridad` (rds-catalogo) |

Código nuevo (paquetes Java):

- `kafka/` (en ambos microservicios): `KafkaConfig` (fábrica de listeners con `AckMode.RECORD`, reintentos
  3 × 2 s y envío a `mesatech.eventos.rechazados`), `EventoPublisher` (envío con `acks=all` e idempotencia,
  espera confirmación 5 s), `RechazoService` (valida y rechaza), `OperacionLogger` (log JSON).
- `seguimiento/` (ms-solicitudes): DTOs `SolicitudCreadaEvent` y `SolicitudEstadoCambiadoEvent`, reglas,
  entidades, listeners y `GET /v1/seguimiento/{solicitudId}`, `GET /v1/seguimiento/atencion`.
- `revision/` (ms-catalogo): DTO `PrioridadRenombradaEvent`, regla, entidad, listener y `GET /v1/revisiones-prioridad`.
- `POST /v1/solicitudes/lote?cantidad=300&etiqueta=C1` (ms-solicitudes): crea solicitudes reales para la prueba de lag.
- BFF: `PUT /api/catalogo/{id}` (ADMINISTRADOR), `GET /api/seguimiento/{id}` (OPERADOR/ADMINISTRADOR).

**Validación en el listener.** Cada listener recibe un DTO tipado y lo valida con Jakarta Validation. Si
falla: registra `RECHAZADO` con campo, motivo y valor (nivel WARN), envía el evento a
`mesatech.eventos.rechazados` con encabezados de origen y **no escribe** en la tabla de negocio. El offset
se confirma igual, así que el siguiente evento válido con la misma key se procesa normalmente.

**Idempotencia.** Cada tabla tiene `event_id` único: si un evento se entrega dos veces, la segunda queda
como `DUPLICADO_SIN_EFECTO` en el log y no crea otra fila.

---

## 2. Tópicos, grupos y contratos

| Tópico | Particiones | Key | Productor | Grupo consumidor | Concurrencia |
| --- | --- | --- | --- | --- | --- |
| `mesatech.solicitud.creada` | 3 | `solicitudId` | ms-solicitudes | `mesatech-solicitudes-atencion` | 3 (`KAFKA_CONCURRENCIA_CREADA`) |
| `mesatech.solicitud.estado` | 3 | `solicitudId` | ms-solicitudes | `mesatech-solicitudes-seguimiento` | 3 (`KAFKA_CONCURRENCIA_ESTADO`) |
| `mesatech.prioridad.renombrada` | 3 | `prioridadId` | ms-catalogo | `mesatech-catalogo-revision` | 3 (`KAFKA_CONCURRENCIA_PRIORIDAD`) |
| `mesatech.eventos.rechazados` | 3 | la del original | ambos (recuperador) | — | — |

Configuración del broker (`ec2-d/compose.yaml`): factor de replicación 1 (un solo broker),
`auto.create.topics.enable=false` (los tópicos se crean a mano con 3 particiones), heap 512 MB.
Productores: `acks=all`, `enable.idempotence=true`, `delivery.timeout.ms=10000`.
Consumidores: `auto-offset-reset=earliest`, commit manual por registro, `max-poll-records=20`.

**Por qué la key es el id.** Kafka envía todos los mensajes de una misma key a la misma partición y una
partición se lee en orden. Así, los cambios de estado de la solicitud 15 siempre se procesan en el orden
en que ocurrieron, aunque haya 3 hilos consumiendo.

Contratos de ejemplo: ver [`eventos/README.md`](eventos/README.md).

---

## 3. Reconstruir AWS desde cero

> Todo en **us-east-1**, en el Learner Lab. Si en algún momento la consola dice que la sesión expiró,
> vuelve al Learner Lab, **Start Lab**, espera el punto verde y abre AWS de nuevo.

### 3.1 Par de claves (1 vez)

EC2 → **Pares de claves** → Crear → nombre `mesatech-ep3`, tipo RSA, formato `.pem` → se descarga. Guárdalo
en la carpeta del proyecto en tu PC (no lo subas a GitHub; `.gitignore` ya lo excluye por extensión si lo
agregas: `*.pem`).

### 3.2 Security groups (6)

EC2 → **Security groups** → Create. VPC por defecto. Crea primero los 4 de EC2 sin reglas que apunten a
otros grupos, guarda, y después edita las reglas (un grupo solo puede apuntar a otro que ya existe).

En todas las EC2, la regla SSH es: **SSH 22 → My IP** y **SSH 22 → prefix list
`com.amazonaws.us-east-1.ec2-instance-connect`** (para el botón *Conectar* del navegador). Nunca 0.0.0.0/0.

| Grupo | Reglas de entrada (además de SSH) |
| --- | --- |
| `sg_ec2_a` | TCP 8080 ← 0.0.0.0/0 (API Gateway no tiene IP fija; el BFF valida el JWT) |
| `sg_ec2_b` | TCP 8081 ← `sg_ec2_a` |
| `sg_ec2_c_rabbitmq` | TCP 5672 ← `sg_ec2_a` y `sg_ec2_b` · TCP 15672 ← My IP |
| `sg_ec2_d_kafka` | TCP 9092 ← `sg_ec2_a` y `sg_ec2_b` (nada más: el broker no queda expuesto) |
| `sg_rds_catalogo` | MySQL 3306 ← `sg_ec2_a` (sin SSH) |
| `sg_rds_solicitudes` | MySQL 3306 ← `sg_ec2_b` (sin SSH) |

### 3.3 Las 2 bases RDS (tardan ~10 min, créalas primero)

RDS → Crear base de datos → **Creación estándar** → MySQL 8 → plantilla **Capa gratuita** (o Desarrollo):

| Campo | rds-catalogo | rds-solicitudes |
| --- | --- | --- |
| Identificador | `rds-catalogo` | `rds-solicitudes` |
| Usuario maestro / contraseña | `admin` / una contraseña tuya | igual |
| Clase | db.t3.micro o db.t4g.micro | igual |
| Acceso público | **No** | **No** |
| Security group | solo `sg_rds_catalogo` (quita `default`) | solo `sg_rds_solicitudes` |
| Copias automáticas | desactivar (ahorra tiempo) | igual |

### 3.4 Las 4 EC2

EC2 → Lanzar instancia. Para cada una: **Ubuntu Server 24.04**, par de claves `mesatech-ep3`, disco 20 GB.
En **Detalles avanzados → Datos de usuario** pega `scripts/user-data-docker.sh` cambiando solo la línea
`NOMBRE_HOST=`. Así Docker, git, python3 y el cliente MySQL quedan instalados solos.

| Nombre | Tipo | Security group | NOMBRE_HOST |
| --- | --- | --- | --- |
| `EC2-A-catalogo-bff` | t3.medium (compila 2 servicios) | `sg_ec2_a` | `ec2-a-catalogo` |
| `EC2-B-solicitudes` | t3.small | `sg_ec2_b` | `ec2-b-solicitudes` |
| `EC2-C-rabbitmq` | t3.small | `sg_ec2_c_rabbitmq` | `ec2-c-rabbitmq` |
| `EC2-D-kafka` | t3.small | `sg_ec2_d_kafka` | `ec2-d-kafka` |

Luego: **IP elástica** → Asignar → Asociar a EC2 A (API Gateway apunta a ella y no cambia al reiniciar).

Anota en un bloc de notas (no en el repo): IP pública de cada EC2, **IP privada** de B, C y D, y el
endpoint de cada RDS.

Comprobar el user-data (en cada EC2, ~3 min después de lanzarla):

```bash
cat ~/LISTO.txt          # debe existir
docker --version && docker compose version
```

Si `docker` dice *permission denied*, sal (`exit`) y vuelve a conectarte.

---

## 4. Desplegar (orden D → C → B → A)

### 4.0 Copiar las carpetas desde tu PC (PowerShell, en la carpeta del proyecto)

```powershell
scp -i .\mesatech-ep3.pem -r .\ec2-d .\eventos .\scripts ubuntu@<IP-publica-D>:~
scp -i .\mesatech-ep3.pem -r .\ec2-c ubuntu@<IP-publica-C>:~
scp -i .\mesatech-ep3.pem -r .\ec2-b .\scripts .\sql ubuntu@<IP-publica-B>:~
scp -i .\mesatech-ep3.pem -r .\ec2-a .\scripts .\sql ubuntu@<IP-publica-A>:~
```

Si `scp` reclama permisos del `.pem` en Windows: clic derecho → Propiedades → Seguridad → deja solo tu usuario.
Luego, en cada EC2: `chmod +x ~/ec2-*/*.sh ~/scripts/*.sh 2>/dev/null`.

### 4.1 EC2 D — Kafka

```bash
cd ~/ec2-d
cp .env.example .env
echo "KAFKA_ADVERTISED_HOST=$(hostname -I | awk '{print $1}')" > .env   # IP privada de D
cat .env
docker compose up -d
docker compose logs --tail 20 kafka      # buscar "Kafka Server started"
./crear-topicos.sh                        # crea los 4 tópicos y muestra PartitionCount: 3
./kafka.sh kafka-topics.sh --list
```

📸 Evidencia: salida de `./crear-topicos.sh` (las 4 descripciones con 3 particiones).

### 4.2 EC2 C — RabbitMQ

```bash
cd ~/ec2-c
cp .env.example .env && nano .env      # pon contraseñas propias (las de pub/sub irán también en A y B)
chmod 600 .env
docker compose up -d
./setup-rabbitmq.sh                     # crea vhost, usuarios, permisos, exchange, cola y binding
```

### 4.3 RDS — usuarios y tablas (desde EC2 A y B)

Antes edita la contraseña `cambiar_password` dentro de cada `.sql` **solo en la EC2** (`nano`), nunca en el repo.

```bash
# EC2 A
mysql -h <endpoint-rds-catalogo> -u admin -p < ~/sql/01_rds_catalogo.sql
# EC2 B
mysql -h <endpoint-rds-solicitudes> -u admin -p < ~/sql/02_rds_solicitudes.sql
```

### 4.4 EC2 B — ms-solicitudes

```bash
cd ~/ec2-b
cp solicitudes.env.example solicitudes.env && nano solicitudes.env
#   DB_URL con el endpoint de rds-solicitudes, DB_PASSWORD
#   RABBIT_HOST = IP privada de C, RABBIT_PASS = la de sub_solicitudes
#   KAFKA_BOOTSTRAP = IP privada de D + :9092
chmod 600 solicitudes.env
docker compose up -d --build            # la primera vez tarda 5-10 min (descarga Maven)
docker compose logs -f ms-solicitudes   # esperar "Started ..." y "partitions assigned"; Ctrl+C para salir
```

### 4.5 EC2 A — ms-catalogo + BFF

```bash
cd ~/ec2-a
cp catalogo.env.example catalogo.env && nano catalogo.env   # RDS, RabbitMQ (pub_catalogo), KAFKA_BOOTSTRAP
cp bff.env.example bff.env && nano bff.env                  # IP privada de B en las 3 URL, CORS
chmod 600 *.env
docker compose up -d --build
docker compose ps
docker compose logs -f ms-catalogo
```

### 4.6 Comprobar que los consumidores están en Kafka (EC2 D)

```bash
cd ~/ec2-d && ./describir-grupos.sh
```

Debes ver los 3 grupos, cada uno con **3 miembros** (CONSUMER-ID distintos) y una partición por miembro.
📸 Evidencia de concurrencia 3.

### 4.7 API Gateway (igual que en la EP2)

HTTP API → integración HTTP a `http://<IP-elastica-A>:8080`:

| Ruta | Destino | Autorizador |
| --- | --- | --- |
| `ANY /v1/{proxy+}` | `http://<IP-elastica-A>:8080/api/{proxy}` | JWT Entra ID |
| `GET /v2/catalogo` | `http://<IP-elastica-A>:8080/api/v2/catalogo` | JWT Entra ID |
| `OPTIONS /{proxy+}` y `OPTIONS /v1/{proxy+}` | mismas integraciones | **ninguno** (preflight) |

Autorizador JWT: emisor `https://login.microsoftonline.com/a2d774d1-6d61-457f-8298-3217272b8234/v2.0`,
audiencia `7ec7e5ba-9693-4758-9e2f-73c0900cd68d`. CORS: origen `http://localhost:3000` (y el túnel si lo usan),
encabezados `authorization, content-type`, métodos `GET, POST, PUT, OPTIONS`. Las rutas nuevas
(`/v1/seguimiento/...`, `PUT /v1/catalogo/{id}`) ya quedan cubiertas por `ANY /v1/{proxy+}`.

### 4.8 Frontend (tu PC)

En `frontend/.env` cambia solo la URL de invocación nueva de API Gateway (mismo formato que en la EP2) y:

```bash
cd frontend && npm install && npm start
```

---

## 5. Pruebas y evidencias

Ten **dos pestañas** abiertas: EC2 D (Kafka) y la EC2 del servicio que estás probando.

### P1 · Solicitud creada → atención (flujo real desde React)

1. En React, como CLIENTE, crea una solicitud con prioridad **ALTA** y otra con **MEDIA**.
2. En EC2 B: `docker exec ms-solicitudes tail -n 5 /app/logs/operacion.jsonl` → `ENVIO_CONFIRMADO` y `EXITO`
   con `PREFERENTE` / `NORMAL`.
3. Resultado en BD (EC2 B): `curl -s localhost:8081/v1/seguimiento/atencion | python3 -m json.tool`

### P2 · Cambio de estado → seguimiento (orden por key)

1. Como OPERADOR: lleva una solicitud CREADA → EN_PROCESO → RESUELTA → (botón Cerrar) CERRADA.
2. EC2 B: `curl -s localhost:8081/v1/seguimiento/<id> | python3 -m json.tool` → 3 filas, en orden, con
   estado anterior y nuevo; EN_PROCESO = CONTINUA_EN_SEGUIMIENTO, RESUELTA y CERRADA = SALE_DE_ATENCION.
3. EC2 D: `./ver-particion.sh mesatech.solicitud.estado <id>` → los 3 mensajes en **la misma partición**
   con offsets crecientes. 📸 Evidencia de orden.

### P3 · Prioridad renombrada → revisión

1. Como ADMINISTRADOR, en la tabla del catálogo, **Renombrar** una prioridad: `MEDIA` → `Media` (formato)
   y luego `Media` → `Moderada` (cambio real).
2. EC2 A: `curl -s localhost:8082/v1/revisiones-prioridad | python3 -m json.tool` → `CORRECCION_FORMATO`
   y `REQUIERE_REVISION`.

### P4 · Validación: inválido rechazado, válido siguiente procesado (6 JSON)

En EC2 D, para cada tópico, primero el inválido y luego el válido con **la misma key**:

```bash
cd ~/ec2-d
./publicar-evento.sh mesatech.solicitud.creada 9001 ../eventos/solicitud-creada.invalido.json
./publicar-evento.sh mesatech.solicitud.creada 9001 ../eventos/solicitud-creada.valido.json
./publicar-evento.sh mesatech.solicitud.estado 9001 ../eventos/solicitud-estado.invalido.json
./publicar-evento.sh mesatech.solicitud.estado 9001 ../eventos/solicitud-estado.valido.json
./publicar-evento.sh mesatech.prioridad.renombrada 9101 ../eventos/prioridad-renombrada.invalido.json
./publicar-evento.sh mesatech.prioridad.renombrada 9101 ../eventos/prioridad-renombrada.valido.json
./ver-particion.sh mesatech.eventos.rechazados       # los 3 inválidos llegaron al tópico auxiliar
```

En EC2 B: `docker exec ms-solicitudes grep -E 'RECHAZADO|EXITO' /app/logs/operacion.jsonl | tail -n 4`
→ `RECHAZADO` con `prioridad: ... (valor=ALTA!!)` y luego `EXITO` del válido.
Comprobar que el inválido **no** escribió: `curl -s localhost:8081/v1/seguimiento/9001` solo muestra el válido.
En EC2 A, lo mismo con `ms-catalogo` y `/v1/revisiones-prioridad`.

Para repetir la prueba otro día agrega `--nuevo-id` (si no, el válido queda como `DUPLICADO_SIN_EFECTO`,
lo que también sirve como evidencia de idempotencia).

### P5 · Incidente de consumer lag: concurrencia 1 vs 3

Misma carga (300 solicitudes) y misma demora artificial (200 ms por evento) para comparar solo la concurrencia.

**Corrida C1 (concurrencia 1)**

```bash
# EC2 B
cd ~/ec2-b
KAFKA_CONCURRENCIA_CREADA=1 KAFKA_DEMORA_CREADA_MS=200 docker compose up -d
# EC2 D (otra pestaña): dejar midiendo
cd ~/ec2-d && ./medir-lag.sh mesatech-solicitudes-atencion 2 lag-c1.csv
# EC2 B: generar la carga
~/scripts/generar-lote.sh 300 C1
```

Mira cómo `TOTAL` sube a ~300 y baja lento (~60 s). Con `./describir-grupos.sh` verás **1 miembro con las
3 particiones**. Cuando llegue a 0, Ctrl+C. 📸

**Corrida C3 (concurrencia 3)**

```bash
# EC2 B
KAFKA_CONCURRENCIA_CREADA=3 KAFKA_DEMORA_CREADA_MS=200 docker compose up -d
# EC2 D
./medir-lag.sh mesatech-solicitudes-atencion 2 lag-c3.csv
# EC2 B
~/scripts/generar-lote.sh 300 C3
```

Ahora hay **3 miembros, una partición cada uno**, y el lag vuelve a 0 en ~1/3 del tiempo. 📸

Al terminar, volver a la configuración normal: `docker compose up -d` (sin variables).

Para el informe: los CSV tienen por fila la hora UTC, partición, CURRENT-OFFSET, LOG-END-OFFSET y lag.
Bájalos a tu PC con `scp -i .\mesatech-ep3.pem ubuntu@<IP-publica-D>:~/ec2-d/lag-c*.csv .`

### P6 · Fallo de Kafka (opcional, muestra el manejo de error)

En EC2 D `docker compose stop kafka`; crea una solicitud en React → se guarda en BD, el log muestra
`FALLO_ENVIO` (no se rompe la API). `docker compose start kafka` para volver.

---

## 6. Log operativo

Cada servicio escribe `/app/logs/operacion.jsonl` (volumen Docker), una línea JSON por evento:

```json
{"fechaUtc":"2026-12-05T15:10:02.418Z","nivel":"INFO","servicio":"ms-solicitudes","tipo":"CONSUMO",
 "grupo":"mesatech-solicitudes-atencion","topico":"mesatech.solicitud.creada","particion":1,"offset":42,
 "key":"9001","eventId":"3f6b2c1e-...","resultado":"EXITO",
 "detalle":"decision=PREFERENTE; solicitudId=9001; prioridad=ALTA; tabla=atencion_solicitud; filaId=7"}
```

Resultados posibles: `ENVIO_CONFIRMADO`, `FALLO_ENVIO`, `EXITO`, `RECHAZADO`, `DUPLICADO_SIN_EFECTO`,
`REINTENTO_n`, `ENVIADO_A_RECHAZOS`. No se registran tokens, contraseñas ni datos personales (el correo
del usuario y la descripción de la solicitud no van al evento ni al log).

Exportar y reconstruir un caso por `eventId`:

```bash
~/scripts/exportar-logs.sh ms-solicitudes        # EC2 B  → operacion-ms-solicitudes.jsonl
~/scripts/exportar-logs.sh ms-catalogo           # EC2 A  → operacion-ms-catalogo.jsonl
~/scripts/buscar-evento.sh <eventId> operacion-ms-solicitudes.jsonl
```

**Entrega:** copia a tu PC los `operacion-*.jsonl` y los `lag-c1.csv` / `lag-c3.csv` dentro de una carpeta
`evidencias/` del repositorio y súbelos en el commit final (no contienen secretos ni datos personales).

---

## 7. Apagar, retomar y problemas típicos

**Al terminar una sesión:** no hace falta borrar nada; el Learner Lab detiene las EC2 y las RDS siguen.
Al volver: Start Lab → iniciar las 4 EC2 → **las IP públicas de B, C, D cambian** (las privadas no) →
en cada EC2 `docker compose ps -a`; los contenedores tienen `restart: unless-stopped` y arrancan solos.

| Síntoma | Causa probable | Solución |
| --- | --- | --- |
| ms-* repite `Connection to node -1 could not be established` | `KAFKA_BOOTSTRAP` mal o 9092 no permitido | revisar IP privada de D y `sg_ec2_d_kafka` |
| Conecta pero luego falla con `mesatech-kafka:9092` | `.env` de D vacío | `KAFKA_ADVERTISED_HOST` = IP privada de D y `docker compose up -d` |
| `UNKNOWN_TOPIC_OR_PARTITION` | no se corrió `crear-topicos.sh` | correrlo en D |
| `describir-grupos.sh` dice que el grupo no existe | el servicio aún no arranca | esperar `partitions assigned` en sus logs |
| 401 en el preflight | falta `OPTIONS` sin autorizador | ver 4.7 |
| `docker compose ps` vacío | contenedor detenido | `docker compose ps -a` y `docker compose up -d` |
| `permission denied` con docker | grupo docker sin aplicar | salir y reconectar |
| La consola de AWS expulsa | sesión del lab vencida | Start Lab |
