# Pruebas de carga (T28)

Cómo medir con k6, **desde el portátil de Yago**, cuánto aguanta el servidor público (`https://app.asaltamontesfemale.com`, D-029), y cómo dejarlo limpio después. Todo lo que hay aquí está **preparado y probado en un Postgres desechable**, pero el agente no tiene acceso al VPS ni ha ejecutado k6: los resultados los pone Yago en una copia de [`reports/load-test-TEMPLATE.md`](reports/load-test-TEMPLATE.md).

Objetivos (D-017, tarea T28): **100 usuarias virtuales concurrentes, p95 < 500 ms en REST, entrega de mensajes p95 < 1 s, 0 errores 5xx**. Además, anotar dónde satura (para la futura migración a hosting).

## 0. Resumen en 10 líneas

```bash
# En el portátil, desde la raíz del repo. Sustituye <vps> por tu alias SSH (PRODUCTION_SETUP.md, paso 4).
export LT_PASSWORD='una-contraseña-larga-solo-para-esta-prueba'   # 12-64 caracteres: A-Za-z0-9 . _ @ % + = -
PSQL='docker exec -i postgres_db sh -c "psql -q -v ON_ERROR_STOP=1 -U \$POSTGRES_USER -d asaltamontes"'

scripts/seed/seed.sh seed | ssh <vps> "$PSQL"                  # 1. datos de prueba (~15 s en la Pi, algo similar en el VPS)
k6 run load/smoke.js                                           # 2. humo: 30 s, comprueba URL, contraseña y seed
k6 run load/prepare-tokens.js                                  # 3. sesiones de las 100 usuarias (≈25 min, UNA vez)
k6 run --summary-export=load/results/navigation.json load/navigation.js    # 4a. navegación (~11 min)
k6 run --summary-export=load/results/chat.json       load/chat.js          # 4b. chat (~11 min)
k6 run --summary-export=load/results/event-burst.json load/event-burst.js  # 4c. ráfaga de inscripciones (~6 min)
# 5. Vaciar: sección 5 de este documento (ANTES de invitar a nadie).
```

`LT_PASSWORD` también hay que pasarlo a k6: `k6 run -e LT_PASSWORD="$LT_PASSWORD" ...` (k6 lee las variables de entorno del proceso, así que con el `export` de arriba basta).

## 1. Decisiones de diseño (y por qué)

### 1.1 Usuarias de prueba y login sin tocar el backend
El servidor público está en `REGISTRATION_MODE=INVITE_ONLY` y con los límites de peticiones activos (`AuthRateLimitFilter`): **login 5/min por IP y por usuaria, refresh 30/min por IP**, registro 3/min. Los 100 usuarios virtuales salen de **una sola IP** (el portátil), así que no pueden hacer 100 logins ni 100 registros en la prueba.

Decisión, sin añadir endpoints ni saltarse nada:
1. **Las cuentas se crean por SQL** en la base de datos (`scripts/seed/`), como haría cualquier operadora con acceso a la BD. No pasa por la API, así que no gasta invitaciones ni límites de registro. Todas llevan la misma contraseña (`LT_PASSWORD`), guardada como **hash bcrypt de coste 10** (el que usa Spring) calculado en la propia BD con `pgcrypto`; la extensión se crea y se borra dentro del script. La contraseña en claro **no está en el repo**: se pasa por variable de entorno y viaja por el túnel SSH (stdin), nunca en la línea de comandos.
2. **El login real se hace una vez y despacio** (`load/prepare-tokens.js`): una usuaria cada 15 s (4/min, por debajo de 5/min) → ≈25 min para 100. Guarda sus *refresh tokens* en `load/data/tokens.json` (ignorado por git; son credenciales válidas 7 días, bórralo al terminar).
3. **Los escenarios solo canjean ese refresh token por un access token** (`POST /auth/refresh`; el refresh no rota y vale 7 días). Esas llamadas se escalonan (rampa de ≥5 min para 100 VUs, o `setup()` espaciado en la ráfaga) para quedar por debajo de 30/min. Si aun así hay un 429, el script espera el `Retry-After` y reintenta.
4. **El propio login sí se mide**, pero acotado: `navigation.js` hace 3 logins/min (`LOGIN_PER_MIN`) con cuentas que no están en el pool (201–300), con su umbral propio (p95 < 1 s, porque bcrypt es lento a propósito).

**No hace falta relajar ningún límite.** Los límites de `asaltamontes.rate-limit.*` son propiedades que el `docker-compose.yml` no pasa como variables de entorno; no las tocamos. Los límites por usuaria (20 mensajes/min por chat, recomendaciones 30/min…) los respetan los escenarios por diseño. Si un día hiciera falta medir el login bajo carga masiva, sería una tarea aparte con su propia decisión.

### 1.2 Seed por SQL con `generate_series`
Un `seed.sql` parametrizable (en vez de 100 000 `INSERT` generados) que se ejecuta en una sola transacción: o entra todo o nada, y se niega a ejecutarse dos veces. Respeta el esquema real V1..V31 (comprobado aplicando las migraciones con Flyway en el backend de `main` y cargando el seed encima): `public_id` UUID v7 (D-021), contadores coherentes (`member_count`, `attendee_count`, `followers_count`), chats de comunidad como los crea `CommunityChatService`, capacidad de eventos respetada. Si una migración futura añade una columna `NOT NULL` a estas tablas, `seed.sql` falla en voz alta y hay que adaptarlo.

Tamaño por defecto (reducido, parametrizable con `LT_*`):

| Qué | Por defecto | Variable |
|---|---|---|
| Usuarias (`lt_u00001…`, `@loadtest.invalid`) | 2 000 | `LT_USERS` |
| …de ellas, el *pool* de k6 (las primeras) | 200 | `LT_POOL` |
| Comunidades (`lt-comunidad-001…`) | 100 (10 % privadas, nunca las salas) | `LT_COMMUNITIES` |
| Salas de chat de k6 (primeras comunidades) | 10 (cada una con 20 usuarias del pool + ~80 más) | `LT_CHAT_ROOMS` |
| Membresías aleatorias por usuaria | 4 | `LT_MEMBERSHIPS` |
| Eventos (+ 1 «Quedada popular (loadtest)», capacidad 60) | 500 | `LT_EVENTS`, `LT_POPULAR_CAPACITY` |
| Mensajes en los chats de comunidad | 100 000 | `LT_MESSAGES` |
| Seguimientos / publicaciones | 20 000 / 5 000 | `LT_FOLLOWS`, `LT_POSTS` |

Los dueños de comunidades y organizadores **no** son del pool, para que las usuarias del pool puedan entrar y salir libremente. Con las cifras de la spec original (5 000 usuarias, 500 000 mensajes…) también funciona, pero tarda y ocupa más disco: súbelas solo si el VPS va sobrado.

### 1.3 Identificar y borrar
Todo lo del seed se reconoce: usuarias por `email LIKE '%@loadtest.invalid'`, comunidades y eventos por ser de esas usuarias. `scripts/seed/cleanup.sql` borra además **lo que las usuarias de prueba generaron durante la prueba** (mensajes, inscripciones, chats de eventos, sesiones, notificaciones…) y **no toca cuentas reales**. Probado: tras sembrar, usar la API (login, WebSocket, inscripción) y limpiar, el recuento de filas de **todas** las tablas coincide con el de antes.

## 2. Requisitos

- **k6** en el portátil ([instalación](https://grafana.com/docs/k6/latest/set-up/install-k6/)). Los scripts usan solo módulos estándar de k6 (`k6/http`, `k6/ws`, `k6/data`, `k6/execution`…). No se han podido ejecutar en la Pi (sin k6 y sin medir en ella, D-016): empieza **siempre por `load/smoke.js`**, que prueba cada pieza en 30 s.
- Acceso SSH al VPS con un usuario del grupo `docker`. Los contenedores tienen nombre fijo en `docker-compose.yml`: `postgres_db`, `backend_app`, `frontend_app`, `db_backup` (no hace falta saber la carpeta del compose).
- Que el VPS esté en `INVITE_ONLY`, con la prueba de humo del deploy en verde. **Haz la prueba con un solo cliente a la vez** y avisa: son 100 usuarias virtuales sobre el servidor de la demo.
- Conexión del portátil estable (Ethernet o Wi-Fi 5 GHz). El p95 incluye la latencia de red portátil → VPS (anótala con `ping app.asaltamontesfemale.com`); si el portátil se satura (CPU > 80 % en k6), los números sobran. 100 VUs es poco para k6.

## 3. Procedimiento

### 3.1 Antes de empezar
1. ¿Hay datos reales en el VPS? `scripts/seed/seed.sh stats | ssh <vps> "$PSQL"`. Si el servidor está vacío (lo esperado, T07c), el vaciado final es la opción B (sección 5). Si ya existe tu cuenta de admin, usa la opción A.
2. Anota la hora de inicio (para borrar después los backups que contengan datos de prueba, sección 5.4).
3. Mira que no haya despliegue en marcha (`gh run list --workflow deploy.yml -L 1`).

### 3.2 Sembrar
```bash
export LT_PASSWORD='...'
PSQL='docker exec -i postgres_db sh -c "psql -q -v ON_ERROR_STOP=1 -U \$POSTGRES_USER -d asaltamontes"'
scripts/seed/seed.sh seed | ssh <vps> "$PSQL"
```
Imprime una fila con los totales (users, communities, memberships, events, messages, follows, posts). Para otro tamaño: `LT_USERS=1000 LT_MESSAGES=50000 scripts/seed/seed.sh seed | ssh ...`. Para ver cómo queda sin sembrar: `scripts/seed/seed.sh seed | less`.

El seed termina con `ANALYZE`, así que las estadísticas del planificador ya reflejan los datos.

### 3.3 Humo
```bash
k6 run load/smoke.js
```
Hace **un** login (`lt_u00001`), un refresh, las lecturas principales, entra y sale del evento popular y manda **un** mensaje al chat esperando que vuelva por el WebSocket. Todo debe quedar en verde (`checks 100 %`). Si falla el login: contraseña distinta a la del seed, seed no cargado, `BASE_URL` incorrecta o límite de peticiones (espera 1 min).

### 3.4 Sesiones del pool (una vez, ≈25 min)
```bash
k6 run load/prepare-tokens.js
```
Es reanudable (si se corta, vuelve a lanzarlo: salta las que ya tienen token). Opciones: `-e TOKENS=100`, `-e LOGIN_EVERY_S=15`. Comprueba que `load/data/tokens.json` tiene 100 entradas. Mientras corre, no hagas login a mano desde la misma IP.

### 3.5 Escenarios
Todos aceptan `-e BASE_URL=...`, `-e VUS=100`, `-e THINK=1` (multiplicador de las pausas; `0.2` = martillear). Los dos primeros, además, `-e RAMP_MIN=5 -e HOLD_MIN=5`. **Deja ≥ 2 minutos entre ejecuciones** (ventanas de los límites y para que las métricas del servidor se asienten). Lánzalos desde la raíz del repo.

| Escenario | Qué hace | Duración | Umbrales (fallan el `k6 run` con código 99) |
|---|---|---|---|
| `load/navigation.js` | Cada VU repite: home (usuaria, feed, sugerencias, notificaciones, chats en paralelo) → lista de eventos → detalle y asistentes → comunidades. + 3 logins/min | rampa 5 min + 5 min + bajada | REST p95 < 500 ms, login p95 < 1 s, 0 5xx, checks > 99 % |
| `load/chat.js` | Cada VU abre un WebSocket STOMP, entra en la sala de su comunidad y manda un mensaje cada 8 s (`SEND_EVERY_S`); cada mensaje lleva su marca de tiempo y **todos los conectados a la sala** miden cuánto tardó en volver | igual | `chat_delivery_ms` p95 < 1 s, 0 `stomp_errors`, 0 5xx |
| `load/event-burst.js` | `setup()` prepara los tokens de las 100 (≈4 min); luego **las 100 a la vez** hacen unirse → detalle → salir del evento popular (capacidad 60, así que la mayoría cae en lista de espera y cada salida promociona a otra) | 90 s (`BURST_S`) | REST p95 < 500 ms, 0 5xx, `attendeeCount <= capacity` siempre |

Métricas propias que salen en el resumen: `server_errors` (5xx o fallos de red; **debe ser 0**), `rate_limited` (429 de los límites del backend: informativo), `chat_delivery_ms`, `chat_sent`/`chat_received`, `join_going`/`join_waitlist`.

Si **fallan los umbrales**, no es un error de la prueba: es el dato. Si es por 429 o por el login, revisa primero que no hubiera otra cosa usando la IP.

### 3.6 Buscar el punto de saturación
Repite `navigation.js` y `chat.js` subiendo `VUS` (50 → 100 → 150 → 200; ojo: hay que tener ≥ `VUS` entradas en `tokens.json`, así que `prepare-tokens.js` con `-e TOKENS=200` antes, y `LT_POOL` ≥ 200 en el seed). Anota la cifra en la que el p95 supera 500 ms, o aparecen 5xx, o `hikaricp_connections_pending` se queda por encima de 0 de forma sostenida. Esa es la capacidad del VPS y el dato para la migración a hosting.

### 3.7 Qué mirar en el servidor mientras corre
Las métricas de Prometheus están en el **puerto de gestión 8081, solo dentro de la red de compose** (no se publica; nunca lo abras). Se leen desde el VPS:

```bash
# Instantánea
ssh <vps> 'docker exec backend_app curl -s localhost:8081/actuator/prometheus' > load/results/prometheus-ANTES.txt

# Muestreo cada 10 s durante la prueba (déjalo en otra terminal y córtalo con Ctrl-C al acabar)
ssh <vps> 'while true; do date +%T; docker exec backend_app curl -s localhost:8081/actuator/prometheus | grep -E "^(hikaricp_connections_(active|idle|pending|max)\{|hikaricp_connections_timeout_total|process_cpu_usage|system_cpu_usage|jvm_memory_used_bytes\{area=\"heap\"|jvm_gc_pause_seconds_(count|sum)|asaltamontes_websocket_sessions_active|asaltamontes_messages_sent_total|executor_active_threads\{.*(clientInbound|clientOutbound)|executor_queued_tasks)"; sleep 10; done' | tee load/results/server-navigation.txt

# Recursos de los contenedores (otra terminal)
ssh <vps> 'docker stats --format "{{.Name}} cpu={{.CPUPerc}} mem={{.MemUsage}}" backend_app postgres_db frontend_app'
```

| Señal | Qué indica |
|---|---|
| `hikaricp_connections_pending` > 0 sostenido, `hikaricp_connections_timeout_total` sube | El pool de BD (10 por defecto) es el cuello de botella. Variable existente: `DB_POOL_SIZE` en `/etc/github-runner.env` (ojo: Postgres tiene `max_connections` 100). |
| `process_cpu_usage` / `system_cpu_usage` ≈ 1 | CPU saturada (bcrypt del login, JSON, recomendaciones). |
| `jvm_memory_used_bytes{area="heap"}` cerca del máximo, GC (`jvm_gc_pause_seconds_sum`) creciendo | Poca memoria para la JVM: `BACKEND_JAVA_OPTS` (`-Xmx`). El contenedor tiene `mem_limit: 768m`. |
| `asaltamontes_websocket_sessions_active` | Debe llegar a ~100 en `chat.js`; si cae a la mitad, hay desconexiones. |
| `executor_active_threads` de `clientOutboundChannelExecutor` pegado a su máximo | El envío de mensajes por el broker simple está saturado (D-007). |
| `http_server_requests_seconds` por `uri` | Qué endpoint es el lento (con histograma, para sacar percentiles en Prometheus/Grafana si lo hay; si no, compara medias `sum/count`). |
| `docker stats` de `postgres_db` | CPU de la BD frente a la del backend. |

Para ver consultas lentas o N+1: activa en el entorno de carga `spring.jpa.properties.hibernate.generate_statistics` **solo si lo decide Yago** (hoy no hay variable de entorno para ello: sería un cambio de código/compose en una PR aparte, con los resultados en la mano). Lo mismo con `worker_connections` de nginx y el tamaño del broker WS: se tocan según el informe, no antes.

### 3.8 Informe
Copia [`reports/load-test-TEMPLATE.md`](reports/load-test-TEMPLATE.md) a `reports/load-test-<AAAA-MM-DD>.md` y rellénala **solo con lo medido**. Los `results/*.json` y los muestreos del servidor no se versionan (están en `.gitignore`); pega en el informe las cifras relevantes.

## 4. Si algo falla

| Síntoma | Causa probable |
|---|---|
| `k6 run`: `The moduleSpecifier "./data/tokens.json" couldn't be found` | Falta `prepare-tokens.js` (o ejecutas desde otra carpeta: lanza siempre desde la raíz del repo). |
| `Cannot get an access token for lt_u...: expired refresh token?` | `tokens.json` caducado (7 días) o de otro servidor, o el seed se borró y se volvió a crear (las sesiones se borran con las cuentas): borra `load/data/tokens.json` y repite 3.4. |
| Muchos 429 en `rate_limited` | Otra cosa usa la IP (tú entrando a mano, otro k6) o ejecutas dos escenarios a la vez. |
| `seed.sh seed` dice «There is already seed data» | Ya sembrado: `scripts/seed/seed.sh cleanup | ssh ...` primero. |
| `WebSocket upgraded (101)` falla | El `Origin` no está permitido (`CORS_ALLOWED_ORIGINS` debe ser vacío o el dominio; el script manda `Origin: BASE_URL`), o Caddy/nginx no pasan el upgrade. |
| El resumen dice `chat_received` = 0 pero `chat_sent` > 0 | Mensajes rechazados: mira `stomp_errors` y los `warn` de la consola (límite de 20 mensajes/min, `SEND_EVERY_S` demasiado bajo). |

## 5. Vaciar después (ANTES de invitar a nadie)

Regla de oro: **nunca** `docker compose down -v`, `docker volume rm`, ni `docker system prune --volumes` en el VPS. El volumen de Caddy (`caddy_data`) guarda el certificado de Let's Encrypt y los límites de emisión son estrictos; ninguno de los comandos de abajo lo toca.

Borra siempre en este orden: **backend parado → base de datos → imágenes → backups → backend arriba → comprobar**. Con el backend parado nadie escribe mientras borras ni queda una conexión WebSocket abierta. Mientras tanto, la web responde 502: avisa si hay alguien dentro.

```bash
PSQL='docker exec -i postgres_db sh -c "psql -q -v ON_ERROR_STOP=1 -U \$POSTGRES_USER -d asaltamontes"'
```

### 5.1 Parar el backend
```bash
ssh <vps> 'docker stop backend_app'        # no se reinicia solo: lo paramos a mano
```

### 5.2 Base de datos — elige UNA
**A) Solo los datos de prueba** (hay cuentas reales que conservar, p. ej. tu admin):
```bash
scripts/seed/seed.sh cleanup | ssh <vps> "$PSQL"
ssh <vps> 'docker exec postgres_db sh -c "psql -U \$POSTGRES_USER -d asaltamontes -c \"VACUUM (ANALYZE)\""'
```
Debe imprimir `seed_users_left = 0`. Borra también lo que las cuentas de prueba generaron durante la prueba. Los *ids* (secuencias) no se rebobinan.

**B) Dejar la base de datos vacía «como nueva»** (lo esperado antes de invitar, T07c: el VPS empieza sin usuarias y creas tu admin después). **Borra también cuentas reales:**
```bash
LT_CONFIRM_WIPE=yes scripts/seed/seed.sh wipe | ssh <vps> "$PSQL"
```
`TRUNCATE … RESTART IDENTITY CASCADE` de todas las tablas de la aplicación; conserva el esquema y `flyway_schema_history`, así que el backend arranca sin migrar. Debe imprimir `users = 0, communities = 0, messages = 0`.

### 5.3 Imágenes subidas
La prueba no sube imágenes (el seed no las usa), pero si alguien subió fotos mientras tanto, o quieres dejar el volumen a cero:
```bash
ssh <vps> 'VOL=$(docker inspect backend_app --format "{{range .Mounts}}{{if eq .Destination \"/data/media\"}}{{.Name}}{{end}}{{end}}"); echo "volumen: $VOL"; docker run --rm -v "$VOL":/data:ro alpine sh -c "find /data -type f | wc -l"'
# Si el recuento es el esperado (0 o solo las de la prueba):
ssh <vps> 'VOL=$(docker inspect backend_app --format "{{range .Mounts}}{{if eq .Destination \"/data/media\"}}{{.Name}}{{end}}{{end}}"); docker run --rm -v "$VOL":/data alpine sh -c "find /data -mindepth 1 -delete"'
```
(Si `MEDIA_DIR` no es el valor por defecto `/data/media`, cambia el destino.) Con la opción A solo tiene sentido si sabes que esas fotos eran de prueba: las fotos de cuentas reales también estarían ahí.

### 5.4 Copias de seguridad con datos de prueba
Los volcados diarios (`postgres_backups`) hechos **después de sembrar** contienen las cuentas de prueba (con su hash). Bórralos para que una restauración futura no las resucite:
```bash
ssh <vps> 'docker exec db_backup ls -l /backups/daily /backups/weekly /backups/media 2>/dev/null'
# Borra los posteriores al seed (cambia la fecha por la de la sección 3.1):
ssh <vps> "docker exec db_backup find /backups -type f \( -name 'asaltamontes-*.dump' -o -name 'media-*.tar.gz' \) -newermt '2026-MM-DD HH:MM' -print -delete"
```
Si ya está activa la copia externa cifrada (T07c3), olvida también sus *snapshots* posteriores al seed con `restic forget --prune` (credenciales según la guía de esa PR). Si no hay ninguno posterior al seed, no hay nada que borrar.

### 5.5 Arrancar y comprobar
```bash
ssh <vps> 'docker start backend_app'
ssh <vps> 'for i in $(seq 1 30); do s=$(docker inspect -f "{{.State.Health.Status}}" backend_app); echo $s; [ "$s" = healthy ] && break; sleep 5; done'
curl -fsS https://app.asaltamontesfemale.com/actuator/health
scripts/seed/seed.sh stats | ssh <vps> "$PSQL"      # todo a 0 (B) o sin seed_users (A)
rm -f load/data/tokens.json                          # en el portátil: ya no valen para nada
```
Arrancar el backend también reinicia los contadores de los límites de peticiones (están en memoria). Con la opción B, crea después tu cuenta de admin y las invitaciones como en la guía de la demo pública (T07c, paso «Primera puesta en marcha»).

### 5.6 Qué NO queda
- Ninguna extensión de Postgres: `pgcrypto` se crea y se borra dentro del propio `seed.sql` (si ya existía antes, no se toca).
- Ningún cambio de código, configuración ni variables en el VPS: los escenarios solo usan la API pública y la BD por SQL.

## 6. Referencia de los scripts

```
scripts/seed/seed.sh      imprime el SQL (seed | cleanup | wipe | stats) con los parámetros LT_*; no se conecta a nada
scripts/seed/seed.sql     el seed (una transacción, no se ejecuta dos veces)
scripts/seed/cleanup.sql  borra solo lo de prueba
scripts/seed/wipe.sql     vacía todas las tablas (exige confirmación explícita)
load/lib/                 configuración, helpers HTTP/sesiones, STOMP mínimo, métricas
load/smoke.js             humo de 30 s
load/prepare-tokens.js    login lento del pool → load/data/tokens.json
load/navigation.js        escenario 1
load/chat.js              escenario 2
load/event-burst.js       escenario 3
```

Probado en la Pi contra Postgres 17 con el esquema real de `main` (Flyway V1..V31) y el backend de `main`: el seed carga 2 000 usuarias, 100 comunidades, 8 216 membresías, 501 eventos, 100 000 mensajes, 23 977 seguimientos y 5 000 publicaciones en ≈12 s; el login de una cuenta del seed, el refresh, el WebSocket STOMP (mensaje entregado), la inscripción/salida del evento popular y las lecturas de los escenarios responden 200; `cleanup` deja todas las tablas con el mismo recuento que antes, conservando una cuenta «real» de control; `wipe` deja todo a 0 conservando `flyway_schema_history`.
