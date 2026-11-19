# T27 — Observabilidad: Sentry, métricas y uptime

- **Estado:** en curso (T27a hecha; T27b (#344) y T27c (#345) hechas, falta que Yago ponga `SENTRY_DSN` en el VPS y la Pi; T27d: Yago monta el monitor externo y el latido de la copia en el VPS, PRODUCTION_SETUP §12; T27e opcional)
- **Fase:** 4 — Demo privada
- **Depende de:** T03 (hecha: perfiles, Actuator `health`/`info`, `X-Request-Id` en MDC). T07c (VPS público con HTTPS, D-029) solo afecta a **cómo se vigila desde fuera** (T27d) y a la CSP; el resto no depende de ello
- **Rama sugerida:** `chore/T27a-metrics-logs` (y `T27b`…`T27e`)
- **Cierra bugs:** —
- **Tamaño:** M → se divide en 5 sub-PRs (ver abajo)
- **Spec:** refinada (2026-11-02; T27b y T27c, 2026-11-18)

## Objetivo
Durante la demo (50–100 usuarias, Raspberry Pi 5 de 4 GB) hay que enterarse de los errores y de las caídas antes de que las testers lo cuenten, **sin quitarle memoria a la app**. Principio rector: lo mínimo que da señal útil; todo lo pesado, fuera de la Pi o apagado por defecto.

## Contexto (estado actual, `main` a 2026-11-02)
- Actuator: `spring-boot-starter-actuator` presente; `management.endpoints.access.default=none` y solo `health` (con probes) e `info` expuestos (`application.properties`); `SecurityConfig` permite `/actuator/health/**` y `/actuator/info`. nginx proxifica solo `/actuator/health`; el resto de `/actuator` devuelve 404. El backend no publica puertos en el host.
- `application-prod.properties`: sin SQL logs, shutdown graceful, compresión. Logs en texto, sin JSON ni rotación configurada en `docker-compose.yml` (sin `logging:`).
- Sin Sentry, Micrometer-Prometheus ni logback-encoder en `pom.xml`/`package.json`.
- Memoria (medida 2026-11-02, Pi con la app, runner y agentes): ~1.9 GB usados de 4 GB, swap ~1.2 GB en uso. Backend `-Xmx512m`, db `mem_limit` 768m (el cgroup de memoria está desactivado en la Pi, D-016/T07a: los `mem_limit` no se aplican, hay que contar con la RAM real). **No hay margen para un stack de observabilidad completo.**
- La app solo es accesible desde la LAN/Tailscale (D-013): **un servicio externo de uptime no puede alcanzarla**; solo sirven comprobaciones desde dentro o "latidos" salientes.

## Comparativa de opciones (decisión recomendada en negrita)

| Necesidad | Opción | RAM en la Pi | Pros | Contras |
|---|---|---|---|---|
| Errores | **Sentry cloud (plan gratuito, región UE)** | 0 (solo SDK: ~10–30 MB de heap, un hilo de envío) | Cero mantenimiento, alertas por email, agrupación | Cuota baja (~5 000 errores/mes), datos fuera: hay que filtrar PII; el navegador necesita salida a internet |
| Errores | Sentry autoalojado | ≥ 8–16 GB recomendados (Kafka, ClickHouse, Redis, Postgres…) | Datos propios | **Inviable en 4 GB** |
| Errores | GlitchTip autoalojado (API compatible con Sentry) | ~300–500 MB (web + worker + Postgres + Redis) | Datos propios, ligero respecto a Sentry | Sigue compitiendo por RAM; mantenimiento extra. Alternativa de segunda opción si Yago rechaza enviar errores a un tercero (el SDK es el mismo, solo cambia el DSN) |
| Métricas | **Actuator + Micrometer Prometheus, endpoint en puerto de gestión no publicado** | ~10–20 MB | Casi gratis; se puede consultar con `curl` desde la Pi | Sin histórico si no hay Prometheus |
| Métricas | Prometheus (opcional, perfil `monitoring`) | ~100–200 MB con retención de 7 días y scrape cada 30 s | Histórico para T28 y para la demo | RAM; apagado por defecto |
| Métricas | Grafana en la Pi | ~150–250 MB | Paneles | **Descartado por defecto**: paneles en el portátil (T27e) o Grafana solo bajo demanda |
| Uptime | **Latido saliente a healthchecks.io (plan gratuito) desde un contenedor mínimo + email/Telegram al fallar** | ~5 MB (script `curl` en bucle, estilo `backup-loop.sh`) | Funciona con la Pi solo en LAN/Tailscale; avisa también si **toda la Pi** se cae (deja de llegar el latido) | Solo dice "arriba/abajo", no latencia |
| Uptime | Uptime Kuma local | ~100–150 MB (Node) | Panel agradable, latencia | No avisa si la Pi se cae (está en la misma Pi); otra imagen más |
| Uptime | UptimeRobot/Better Stack hacia la URL | 0 | Ping externo real | **Imposible** mientras el servidor no sea público (D-013) |

## Principios
1. **PII nunca a Sentry** (`sendDefaultPii=false`): ni email, ni nombre, ni IP, ni cuerpos de petición, ni cabeceras `Authorization`/`Cookie`, ni contenido de mensajes. La única identidad enviada es el `public_id` de la usuaria (UUID, D-021), nunca el id interno ni el email. Se filtra en `beforeSend`/`beforeBreadcrumb` (backend y frontend) y hay test.
2. **Todo apagado por defecto y por configuración**: sin DSN no se inicializa Sentry; sin perfil `monitoring` no arranca Prometheus. Cumple "Nada de secretos en el repo": DSN y tokens por variable de entorno (`.env.example`, `docker-compose.yml`, README).
3. **`/actuator/prometheus` nunca por el puerto público** ni por nginx. Se expone en un **puerto de gestión separado** (`management.server.port`, p. ej. 8081) que el compose no publica; así no hace falta tocar `SecurityConfig` ni la autenticación (D-012). Debe verificarse que nginx sigue devolviendo 404 a `/actuator/*` salvo `health`.
4. Toda imagen nueva existe para `linux/arm64` (D-016): `prom/prometheus` y `grafana/grafana` sí; verificar antes de fijar la etiqueta.
5. Cardinalidad baja en métricas: nada de `username`/`public_id` como etiqueta; rutas por plantilla (`/api/users/{username}`), no por URL real.

## División en sub-PRs

### T27a — Actuator/Micrometer, logs JSON y rotación (backend + compose) · independiente de T07c · **hecha**
> Nota de implementación: con `management.server.port`, Actuator deja de servirse en el 8080, así que el healthcheck del compose y el proxy `/actuator/health` de nginx pasan a apuntar a `:8081` (el acceso externo a `/actuator/health` por nginx no cambia). El perfil `test` también usa un puerto de gestión aleatorio para reutilizar el contexto único de los IT.
**Alcance**
- `micrometer-registry-prometheus`. `management.server.port=8081` (solo en `prod`; en `dev` mismo puerto), exposición de `health,info,prometheus` **solo en el puerto de gestión**. El healthcheck del compose y el proxy de nginx pasan a `/actuator/health` en el puerto de gestión 8081 (hacia fuera, `/actuator/health` por nginx no cambia).
- Métricas de negocio mínimas: gauge de sesiones WebSocket activas (eventos `SessionConnectedEvent`/`SessionDisconnectEvent`), contador de mensajes enviados, tiempo de petición HTTP con histograma p95 (`management.metrics.distribution.percentiles-histogram.http.server.requests=true` solo para el servidor, no para clientes), pool Hikari y JVM (ya incluidos). Etiqueta común `application`/`env`.
- Logs JSON en `prod` con `logstash-logback-encoder` (`logback-spring.xml` con perfil: texto en `dev`), incluyendo `requestId` del MDC de T03 y sin datos personales (no loguear emails, cuerpos ni tokens; revisar los `log.*` existentes y registrar como BUG-xxx lo que se encuentre, sin arreglarlo en esta PR si es ajeno).
- `docker-compose.yml`: `logging: driver: json-file, options: {max-size: 10m, max-file: "3"}` en todos los servicios.
**Criterios de aceptación**
- [ ] Desde el contenedor backend, `curl localhost:8081/actuator/prometheus` devuelve métricas; desde el host/LAN, `:8081` no es accesible y `/actuator/prometheus` por nginx da 404.
- [ ] Las métricas incluyen `http_server_requests_seconds_bucket`, `hikaricp_connections_active`, `jvm_memory_used_bytes` y el gauge de WS (sube y baja al conectar/desconectar).
- [ ] En `prod` cada línea de log es JSON válido con `requestId`; en `dev` sigue siendo texto legible.
- [ ] El consumo extra de RAM del backend es < 30 MB (medido con y sin la PR, mismo escenario) y el arranque no se ralentiza > 3 s.
**Tests**: IT (`@SpringBootTest` con puerto de gestión aleatorio) que comprueba que `/actuator/prometheus` responde en el puerto de gestión y **no** en el principal, y que `/actuator/env`/`/actuator/heapdump` siguen sin existir; test unitario del gauge de WS; test de que el JSON de log contiene `requestId` y no el cuerpo de una petición de login.

### T27b — Sentry en el backend (backend) · D-043 · `security-reviewer` (datos personales)
**Alcance** (con T47: una sola imagen para la Pi y el VPS)
- `sentry-spring-boot-starter-jakarta` (versión compatible con Spring Boot 3.5). `SENTRY_DSN` vacío = desactivado (sin cliente ni hilo). `environment` = `SENTRY_ENVIRONMENT` (p. ej. `production` en el VPS, `staging` en la Pi), **por variable de entorno de runtime**, no el perfil de Spring (el perfil es `prod` en los dos). `release` = `APP_VERSION` (la versión `vX.Y.Z` de la imagen, que el compose ya pasa al contenedor); si vale `local`, se envía como `local`.
- Variables nuevas (`.env.example`, `docker-compose.yml` para `backend`, README): `SENTRY_DSN`, `SENTRY_ENVIRONMENT`.
- `send-default-pii=false`, sin breadcrumbs de SQL con parámetros ni de cuerpos HTTP, `traces-sample-rate=0`, `max-request-body-size=never`. `BeforeSendCallback` que borra `request.headers`, `request.cookies`, `request.data`, `request.query_string`, `user.email`, `user.ip_address`, `user.username` y deja solo `user.id = public_id`; revisar también `extra`, `contexts` y el texto de la excepción por si lleva un email o un token.
- Solo errores inesperados: ni 4xx, ni `AccessDenied`, ni validación, ni excepciones de dominio que mapean a 4xx. El manejador global de T04 sigue dando el mismo `ProblemDetail`.
- Alertas: regla «nuevo error» → **correo de Yago** (en la web de Sentry; se documenta, no es código).
- **Política de privacidad (T25c):** Sentry como encargado (UE, solo datos técnicos de los errores, sin datos personales ni contenido; hoy el texto dice que no está activado). Subir `TERMS_VERSION` y `UPDATED_AT` en el front y en el backend, como exige `legalDocuments.js`. **Marcarlo en «Riesgos» de la PR: el texto lo aprueba Yago en la revisión.**
- **Parte de Yago (va en la PR):** crear la cuenta de Sentry en **región UE** y **dos proyectos** (backend y frontend); regla de alerta por correo; poner `SENTRY_DSN` y `SENTRY_ENVIRONMENT` en `/etc/asaltamontes.env` del VPS y en el env de la Pi; si quiere source maps, el secreto `SENTRY_AUTH_TOKEN` en GitHub (T27c).
**Criterios de aceptación**
- [ ] Sin `SENTRY_DSN`, no hay hilo ni cliente de Sentry (test de contexto).
- [ ] Un 500 provocado aparece en Sentry con `release` y `environment`, sin cabeceras, cookies, cuerpo, query ni email.
- [ ] Un 404/403/422 no genera evento.
- [ ] Heap extra medido < 30 MB.
**Tests**: unitario del `BeforeSendCallback` con un evento cargado de PII (sale limpio); IT con un `Transport` falso que captura eventos (500 → 1 evento sin PII; 4xx → 0); test de contexto con DSN vacío. Un solo `./mvnw verify` a la vez; sin contextos de Spring nuevos (BUG-134).

### T27c — Sentry en el frontend (frontend + CSP + CI) · D-043 · depende de T27b (política de privacidad) · `security-reviewer`
**Alcance** (con T47: una sola imagen para la Pi y el VPS, nada de `VITE_*` en el build)
- `@sentry/react` cargado con `import()` dinámico **solo si hay DSN** en la configuración de runtime. `frontend/docker/40-runtime-config.sh` y `runtimeConfig.js` (T47a) ganan `sentryDsn`, `sentryEnvironment` y `sentryRelease` en `/config.js`, con el mismo criterio de validación estricta (caracteres admitidos del DSN, sin interpolar a ciegas). Variables en el compose para `frontend`: `SENTRY_FRONTEND_DSN`, `SENTRY_ENVIRONMENT`; el `release` sale de `APP_VERSION` (la versión `vX.Y.Z` de la imagen, que el compose ya pasa). Orden de lectura como el resto: runtime manda, `VITE_*` solo en desarrollo.
- `ErrorBoundary` en la raíz con pantalla amable en español (`DESIGN.md`, `/ui-review`). `sendDefaultPii: false`, sin Replay, `tracesSampleRate: 0`, sin breadcrumbs de `console`, DOM con texto ni `fetch` con URL completa (las URLs se reducen a plantilla: pueden llevar `username`/`slug`). `beforeSend` borra `user`, cookies, cabeceras y query strings (URLs firmadas de fotos con `?e=&s=`).
- Identidad: `Sentry.setUser({id: publicId})` al iniciar sesión, `setUser(null)` al cerrar.
- **CSP:** sin túnel por nginx. `connect-src` añade solo el host de ingest de la UE (`https://*.ingest.de.sentry.io`); revisar dónde se fija la CSP (Caddy del VPS y/o nginx) y que la Pi (HTTP) siga funcionando.
- **Source maps, solo si existe `SENTRY_AUTH_TOKEN`** como secreto de GitHub: `build.sourcemap: 'hidden'` y subida con `sentry-cli` **en `images.yml`** (durante el build de la imagen `frontend`, con el secreto como *BuildKit secret*, nunca como build arg ni en una capa), con `release` = la versión `vX.Y.Z` de ese publish. Los `.map` **no entran en la imagen final** (etapa final del Dockerfile sin ellos) y nginx devuelve 404 a `*.map`. Sin el secreto, el build no sube nada y los stacks quedan minificados. En los pull requests nunca se usa el secreto.
- **Parte de Yago (va en la PR):** el proyecto de frontend en Sentry (UE) y su DSN, `SENTRY_FRONTEND_DSN` y `SENTRY_ENVIRONMENT` en el VPS y la Pi, y opcionalmente `SENTRY_AUTH_TOKEN` (token de organización con permiso de releases/source maps) en los secretos de GitHub.
**Criterios de aceptación**
- [ ] Sin DSN la app funciona igual y no hace peticiones a Sentry ni descarga el chunk.
- [ ] Un error de render provocado muestra el `ErrorBoundary` y llega a Sentry sin URL con query, sin email ni texto de mensajes.
- [ ] El bundle inicial crece < 5 KB gz (el SDK va en un chunk aparte; informe de `vite build` en la PR).
- [ ] Los `.map` no son descargables y no están en la imagen final.
- [ ] La misma imagen sirve a la Pi y al VPS con distinto DSN/environment.
**Tests**: Vitest del `beforeSend` (evento con PII, URL firmada y breadcrumb de clic → limpio), del `ErrorBoundary`, de que sin DSN no se llama a `Sentry.init` ni se importa el SDK, y de `readRuntimeConfig` con y sin los valores nuevos; `scripts/frontend/test/test-runtime-config.sh` ampliado; `/ui-review` de la pantalla de error.

### T27d — Uptime y alertas (compose + scripts + docs) · el latido saliente no depende de T07c; una comprobación desde fuera sí
> **Estado (2026-11-18):** el código (`offsite-sync.sh` con latido, PRODUCTION_SETUP §12) está hecho; Yago está montando el monitor externo y el latido en el VPS.
> **D-029 (2026-11-03):** con la demo en un VPS público, un monitor externo (UptimeRobot, Better Stack o healthchecks.io) sí puede comprobar `https://<dominio>/actuator/health`: es la opción recomendada. El latido saliente sigue valiendo para la Pi.
>
> **Implementación (2026-11-11):** el alcance de abajo era para la Pi. En el VPS queda así: **UptimeRobot** (monitor de palabra clave `UP` sobre `https://<dominio>/actuator/health`, cada 5 min) sustituye al servicio `heartbeat`, que no se añade. El latido de la noche **no** se envía desde `backup-loop.sh`, porque la imagen `postgres:17` no trae `curl`: lo envía `offsite-sync.sh` (T07c3) a healthchecks.io con `/start`, éxito y `/fail`. Como la copia rechaza un dump de más de 26 h, ese único latido cubre el dump, la copia externa y el servidor apagado de noche. La Pi no se vigila. Configuración: `PRODUCTION_SETUP.md` §12.
**Alcance**
- Servicio `heartbeat` en el compose (imagen mínima, p. ej. `alpine` + `curl`, estilo `scripts/backup/backup-loop.sh`): cada 60 s consulta `http://frontend/actuator/health` (el camino real que usan las usuarias, vía nginx) y, si responde `UP`, hace `curl` a `HEALTHCHECKS_PING_URL`; si no, al `/fail`. Sin la variable, el servicio no arranca (perfil o `command` que sale). Sin puertos publicados, `restart: unless-stopped`, RAM ~5 MB.
- Alertas en healthchecks.io (email; Telegram opcional) con periodo 1 min y gracia 3 min: avisan tanto si la app falla como si la Pi/Docker deja de enviar latidos.
- Segundo latido para el contenedor `backup` (hoy el healthcheck por antigüedad solo lo ve Docker): ping tras cada dump correcto (`HEALTHCHECKS_BACKUP_URL`, opcional). Pequeña edición en `scripts/backup/backup-loop.sh`.
- README: qué se vigila, cómo recibir avisos, qué hacer si salta.
- Alternativa documentada (no instalada): Uptime Kuma como perfil `monitoring` (~100–150 MB) si Yago quiere panel de latencia.
**Criterios de aceptación**
- [ ] Parando el contenedor backend, en ≤ 5 min llega el aviso; al recuperarlo, llega la recuperación.
- [ ] Apagando el servicio `heartbeat` (simula caída de la Pi), también salta la alerta.
- [ ] Sin `HEALTHCHECKS_PING_URL` el despliegue no cambia y no hay errores en logs.
**Tests**: prueba manual descrita en la PR (parar backend, observar aviso); `shellcheck` del script; test sencillo del script contra un servidor HTTP falso (`nc`/`python -m http.server`) en CI si es barato.

### T27e — Prometheus y paneles opcionales (compose, perfil `monitoring`) · independiente de T07c · **opcional, solo si hay RAM y Yago lo quiere**
**Alcance**
- Perfil `monitoring` del compose con **solo Prometheus** (`prom/prometheus`, arm64): scrape cada 30 s de `backend:8081`, `--storage.tsdb.retention.time=7d`, `--storage.tsdb.retention.size=500MB`, puerto solo en `127.0.0.1`, `mem_limit` 256m. Se levanta a mano (`--profile monitoring`), no en el deploy automático.
- Panel: JSON de Grafana versionado (`ops/grafana/asaltamontes.json`) con RPS, p95, 5xx, pool Hikari, sesiones WS y JVM, para importarlo en un Grafana **del portátil de Yago** apuntando a Prometheus por túnel SSH/Tailscale (Grafana en la Pi solo bajo demanda). Útil sobre todo para T28 (k6).
- Documentar el coste de RAM medido con y sin el perfil.
**Criterios de aceptación**
- [ ] `docker compose --profile monitoring up -d prometheus` arranca y muestra el target del backend `UP`.
- [ ] El panel importado muestra las seis series con datos reales tras generar tráfico.
- [ ] Sin el perfil, `docker compose up` no cambia respecto a hoy.
- [ ] RAM de Prometheus < 200 MB tras 24 h (se anota en la PR).
**Tests**: `docker compose config` válido con y sin perfil (paso de CI barato); prueba manual descrita. No se testean los paneles.

## Orden y dependencias
T27a primero (base de métricas y logs). T27b y T27c son independientes entre sí y de T27a (pueden ir en paralelo, ambas necesitan la decisión 1 y la cuenta de Sentry de Yago). T27d independiente (necesita cuenta en healthchecks.io). T27e al final y opcional. **Ninguna es bloqueada por T07c**; con HTTPS (T07c) hay que revisar `connect-src` de la CSP si se añade, y el `heartbeat` apuntará al mismo origen interno.

## Fuera de alcance
- Tracing distribuido/APM y Session Replay (coste, privacidad).
- Alertas de negocio (picos de denuncias, etc.) y logs centralizados (Loki/ELK): demasiado pesado para la Pi.
- Pruebas de carga (T28), aunque T27e las ayuda.
- Monitorización del host (CPU, disco, temperatura de la Pi): `node_exporter` es una posible mejora posterior; mientras tanto basta `docker stats`/`vcgencmd`.

## Riesgos
- **RAM**: la Pi ya usa swap. Cada pieza declara su coste y se mide en su PR; si el backend con Sentry+Micrometer sube > 60 MB en total, se revisa. Prometheus nunca arranca en el deploy automático.
- **Fuga de PII a un tercero** (Sentry): mitigado con `sendDefaultPii=false`, `beforeSend` con tests, sin Replay, y región UE. Revisar con el agente `security-reviewer` T27b/T27c (datos personales).
- **Cuota gratuita de Sentry**: una excepción en bucle puede agotarla en minutos. Mitigar con `sample-rate`/`ignoreErrors`, deduplicación y regla de "spam protection" de Sentry; tras la demo, evaluar.
- **Puerto de gestión expuesto por error**: si alguien publica `8081` en el compose o lo proxifica por nginx, las métricas quedan abiertas en la LAN. Cubierto por el IT y por un comentario en el compose.
- **URLs con datos** en breadcrumbs/eventos (`username`, `slug`, `?e=&s=` firmados): se sanean (T27c).
- **Salida a internet**: los contenedores de la Pi y el navegador de las testers necesitan alcanzar Sentry/healthchecks.io; si la red de casa o Tailscale limitan salida, fallan en silencio (el SDK no debe bloquear ni lanzar).
- **Logs JSON**: más bytes por línea; la rotación 10m×3 por servicio acota el disco (microSD).

## Preguntas abiertas para Yago
1. ✅ **Resuelta (D-043, 2026-11-18): Sentry cloud, región UE, plan gratuito.** (Pregunta original: ¿errores a Sentry cloud (UE) o prefieres que no salgan datos de la Pi?) *Recomendación*: Sentry cloud con región UE y PII filtrada: autoalojar Sentry es inviable en 4 GB; si no, GlitchTip (~300–500 MB) cambiando solo el DSN. Necesito que crees la cuenta/proyectos (backend y frontend) y me pases los DSN como variables (nunca en el repo).
2. **¿Vigilancia de uptime con latido saliente (healthchecks.io) en vez de ping externo?** *Recomendación*: sí, porque la app no es pública (D-013); Uptime Kuma solo si quieres panel de latencia y aceptas ~100–150 MB. Necesito cuenta y la URL de ping; ¿email o Telegram?
3. **¿Hace falta Prometheus en la Pi para la demo?** *Recomendación*: no; basta T27a (métricas disponibles con `curl`) y activar T27e solo durante las pruebas de T28. Grafana en tu portátil, no en la Pi.
4. **Source maps en Sentry**: ¿añadimos `SENTRY_AUTH_TOKEN` como secreto de GitHub para subirlos en el deploy? *Recomendación*: sí si Sentry cloud; si no, stacks minificados aceptables en la demo.
5. **¿Túnel de Sentry por nginx (`/monitoring`)?** *Recomendación*: no en la demo (más superficie y configuración); abrir `connect-src` al host de ingest.
6. **Activar el cgroup de memoria de la Pi** (pendiente de T07a): sin él los `mem_limit` no se aplican y un servicio de monitorización descontrolado podría tumbar la app. *Recomendación*: activarlo antes de T27e.
7. **Retención y avisos**: ¿alertas a tu email personal o a un alias de la comunidad? *Recomendación*: tu email, hasta que haya más de una persona de guardia.
