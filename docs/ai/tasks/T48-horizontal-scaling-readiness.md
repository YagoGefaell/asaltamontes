# T48 — Preparar el backend para varias réplicas

- **Estado:** pendiente (🔍 **solo spec**; no se implementa hasta que las pruebas de carga (T28) o el crecimiento lo pidan y Yago dé el OK)
- **Fase:** Escalado (D-042)
- **Depende de:** T47 (imágenes por versión), T28 (números reales)
- **Rama sugerida:** `feat/T48a-stomp-broker-relay`, `feat/T48b-shared-rate-limit`, `feat/T48c-scheduler-lock`, `feat/T48d-s3-media`, `chore/T48e-multi-replica-compose`
- **Cierra bugs:** —
- **Tamaño:** L (varias PRs; cada una tiene sentido por sí sola)
- **Origen:** Yago, 2026-11-16: si el producto escala a unos cuantos miles de usuarias, poder soportarlas fácilmente con varias réplicas. Decisión en D-042.

## Objetivo
Que se puedan levantar **N réplicas del backend** detrás de nginx sin que nada se rompa, manteniendo el monolito modular (D-001). Con esto hecho, el orquestador (Compose con `deploy.replicas`, k3s…) es configuración, no código.

## Qué impide hoy tener dos réplicas (inventario a 2026-11-16)

| Estado en memoria | Dónde | Qué pasa con 2 réplicas | Solución propuesta | Sub-PR |
|---|---|---|---|---|
| Broker STOMP en memoria (`SimpleBroker`) | config de WebSocket (D-007) | Un mensaje enviado en la réplica A no llega a quien está conectada a la B | **RabbitMQ** con el plugin STOMP como *broker relay* (`enableStompBrokerRelay`). Los envíos ya van por id de usuaria (`convertAndSendToUser`), así que el código de dominio no cambia | T48a |
| Registro de usuarias conectadas (`SimpUserRegistry`) | push «no avisar si tiene la app abierta» (T42b), «conectadas ahora» (T46a) | Cada réplica solo ve a las suyas | Registro multi-servidor de Spring (`userRegistryBroadcast` + `MultiServerUserRegistry`) sobre el relay | T48a |
| **Presencia de la app** (`push/service/AppPresence`: por sesión, si está visible y qué chat tiene abierto; T49a, D-046) | `PushDispatcher` (qué push se omite) | Cada réplica solo conoce las sesiones suyas y el push se decidiría con datos a medias: se mandaría de más (o se omitiría de menos) | Llevarla a un **registro compartido** (Redis, o el de T48b) con TTL de unos 30 s renovado por los latidos; el `SimpUserRegistry` multi-servidor no basta porque no guarda visible/chat | T48a |
| Rate limit (`infrastructure/ratelimit/RateLimiter`, `ConcurrentHashMap`) y límites por usuaria | auth, registro, acciones | Cada réplica cuenta por separado: el límite real se multiplica por N | **Redis** (Bucket4j con backend Redis, o contadores con `INCR`+`EXPIRE`). Alternativa sin servicio nuevo: tabla en Postgres; justificar con medidas | T48b |
| 10 tareas `@Scheduled` (`*/maintenance/*`, `AccountPurgeJob`, `EventReminderJob`, `MediaOrphanCleanupJob`, `CommunityActivityStatsJob`…) | varios dominios | Se ejecutan N veces: recordatorios duplicados, purgas concurrentes | **ShedLock** con proveedor JDBC (tabla `shedlock` por migración) | T48c |
| Media en volumen local (`FileSystemMediaStorage`, D-004) | `media/` | Una réplica no ve los ficheros que subió otra (salvo volumen compartido en el mismo host) | Implementación **S3** de `MediaStorage` (Hetzner Object Storage o R2), ya prevista en D-004. Con un solo host, el volumen compartido basta temporalmente | T48d |
| Cachés locales (si las hay cuando se haga: TanStack es front; revisar backend) | — | Datos viejos en otra réplica | Inventariar al refinar; TTL corto o invalidación por Redis pub/sub | — |
| Caché de cifras del panel (T46a) | `admin/` | Cifras ligeramente distintas por réplica | Aceptable (5 min) | — |

Después: **T48e**, compose con `backend` escalado (`deploy.replicas` o `--scale`), nginx con `upstream` y balanceo, healthchecks por réplica, RabbitMQ y Redis con imágenes **arm64** y límites de memoria. Verificar que Flyway con varias réplicas arrancando a la vez es seguro (usa bloqueo de BD) y que el apagado ordenado (`server.shutdown=graceful`) cierra los WebSocket sin perder mensajes.

## Descartado (D-042)
- **Servidor XMPP** (ejabberd, Prosody…) para el chat: obligaría a rehacer en XMPP los bloqueos, la moderación, los chats en los que solo escribe la moderación (D-033), editar en 15 min (D-034), chats de quedada y comunidad, y a integrarlo con la autenticación (D-012). Aporta federación y cifrado de extremo a extremo, que no se necesitan. El relay STOMP da el escalado horizontal del chat actual con poco código.
- **Microservicios**: se mantiene el monolito modular (D-001). Se extrae un módulo a un proceso aparte solo si una medida lo justifica (p. ej. el envío de push o el procesado de imágenes como *workers* que consumen de RabbitMQ), y sigue en el mismo repo.
- **k3s/Kubernetes ahora**: con un solo VPS no da alta disponibilidad y añade consumo y operación. Se replantea con más de un nodo o cuando Compose se quede corto; T47 y T48 dejan la app lista para ello.

## Criterios de aceptación (de T48 en conjunto)
- [ ] Con 2 réplicas: un mensaje privado y uno de grupo llegan en tiempo real a usuarias conectadas a réplicas distintas.
- [ ] El rate limit de login se aplica una sola vez en total, no por réplica.
- [ ] Cada tarea programada se ejecuta una sola vez por ciclo.
- [ ] Una foto subida por una réplica se sirve desde la otra.
- [ ] Apagar una réplica: sus clientes se reconectan a la otra (T11) sin perder mensajes enviados.
- [ ] Con 1 réplica, todo sigue igual que hoy (los servicios nuevos son opcionales por configuración mientras se haga por partes).

## Tests requeridos
- Integración con Testcontainers de RabbitMQ (relay) y Redis; test con dos contextos de Spring para el envío entre réplicas si es viable; ShedLock con dos ejecutores.
- Prueba de carga (T28) antes y después, con los números en la PR.

## Notas y riesgos
- Memoria: RabbitMQ (~150 MB) y Redis (~30 MB) caben en el CAX21 (8 GB), no en la Pi junto a todo lo demás: en la Pi, perfil opcional.
- El orden recomendado es T48c (barato y evita duplicados en cuanto haya dos instancias, incluso durante un despliegue) → T48a → T48b → T48d → T48e.
