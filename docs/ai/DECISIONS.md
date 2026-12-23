# Decisiones

Registro de decisiones de arquitectura y producto. **Ya están tomadas**: no se re-discuten salvo que aparezca información nueva, y en ese caso se propone el cambio en una PR `docs/` explicando qué ha cambiado.
Formato: contexto → decisión → consecuencias. Las nuevas se añaden **al final** con el siguiente número.

## D-001 · Monolito modular en Spring Boot (2026-10-21)
- **Contexto:** objetivo de miles de usuarias concurrentes, un solo desarrollador y poco tiempo.
- **Decisión:** se mantiene un único backend Spring Boot organizado por dominios (`auth`, `user`, `community`, `message`, `event`…). Nada de microservicios.
- **Consecuencias:** los dominios se comunican mediante servicios o eventos de dominio de Spring (`ApplicationEventPublisher`), no accediendo a los repositorios de otros dominios. Esto facilita extraer un módulo en el futuro si hiciera falta.

## D-002 · Entorno objetivo: el servidor privado de Yago (2026-10-21)
- **Contexto:** la app está en desarrollo; primero se busca calidad y después hosting.
- **Decisión:** todo se diseña para funcionar en el servidor privado con Docker Compose, desplegado por el runner self-hosted al hacer merge a `main`. El hosting (VPS público o gestionado) se decide después de la demo privada.
- **Consecuencias:** se prefieren servicios autoalojables en el compose (MinIO, backups, Uptime Kuma) con APIs estándar (S3, SMTP) que permitan migrar a servicios gestionados sin reescribir código.

## D-003 · Migraciones con Flyway (2026-10-21)
- **Decisión:** el esquema se versiona con Flyway; Hibernate usa `ddl-auto=validate`. Una migración mergeada nunca se edita.

## D-004 · Imágenes en el sistema de archivos detrás de `MediaStorage` (2026-10-21, revisada)
- **Decisión (Yago, 2026-10-21):** para la demo, los ficheros se guardan en un volumen de Docker (`media_data`) detrás de la interfaz `MediaStorage` (`FileSystemMediaStorage`). Las subidas pasan por el backend, que valida, quita el EXIF y genera las variantes; nginx sirve `/media/` directamente desde el volumen (solo lectura). Cuando haya hosting, se añade una implementación S3/R2 de la misma interfaz (y, con ella, las URLs prefirmadas).
- **Motivo:** MinIO dejó de publicar imágenes Docker comunitarias en octubre de 2025 y su repositorio está archivado; un servicio S3 adicional (Garage, SeaweedFS) no compensa en la Pi (D-016).
- **Consecuencias:** nunca se guardan binarios en Postgres. El volumen `media_data` necesita su propio backup (el de T07b solo cubre la BD). El código fuera de `media/` no conoce rutas de disco: solo `MediaStorage` y URLs públicas.
- **Historial:** la versión inicial elegía MinIO + AWS SDK v2 con URLs prefirmadas.

## D-005 · Mapas con Leaflet y OpenStreetMap (2026-10-21)
- **Decisión:** Leaflet + `react-leaflet` con tiles de OSM y atribución visible. Sin PostGIS de momento (basta con un bounding box sobre lat/lng indexados).
- **Consecuencias:** hay que respetar la política de uso de tiles de OSM. Con tráfico real, pasar a un proveedor de tiles (MapTiler…) o servir tiles propios.

## D-006 · App móvil como PWA (2026-10-21)
- **Modificada por D-051 (2026-11-30):** la PWA vuelve a ser la plataforma activa hasta cerrar la Fase 1 del brief.
- **Decisión:** la app se hace instalable como PWA. Una app nativa se valorará después de la demo.
- **Consecuencias:** diseño mobile first y HTTPS obligatorio en el servidor para el service worker.
- **Ampliada por D-035 y D-037 (2026-11-09):** la app principal pasa a ser nativa con React Native (Expo); la PWA solo recibe arreglos y la web queda como apoyo.

## D-007 · WebSocket con SimpleBroker mientras haya una sola instancia (2026-10-21)
- **Decisión:** se mantiene el broker STOMP en memoria. Cuando haga falta más de una instancia del backend, se pasará a un relay (RabbitMQ STOMP o Redis pub/sub).
- **Consecuencias:** no se guarda estado de sesión WS fuera de lo que gestiona Spring. Los envíos a usuarias se hacen por id (`convertAndSendToUser(id)`), para que el cambio sea transparente.

## D-008 · Prioridades de producto (2026-10-21)
- **Decisión (Yago):** 1) Chat, 2) Quedadas/eventos, 3) Comunidades. El feed social genérico tiene menos prioridad.

## D-009 · Flujo de trabajo por PRs con revisión humana (2026-10-21)
- **Decisión (Yago):** cada unidad de trabajo va en su propia rama y su propia PR. Yago revisa y mergea siempre; Claude nunca mergea ni commitea en `main`. Claude puede tener varias PRs abiertas a la vez (límite WIP 4). El merge es squash con título en formato conventional commit.

## D-010 · Estado vivo local en `.ai/` (2026-10-21)
- **Contexto:** si el estado de trabajo (en curso, en revisión) estuviera en archivos versionados, las PRs paralelas chocarían entre sí.
- **Decisión:** las especificaciones de tareas y bugs se versionan, cada una en su archivo, y su `Estado` final se cambia en la PR que las cierra. El estado intermedio y el diario de sesiones viven en `.ai/`, que está ignorado por git, en el checkout principal.
- **Consecuencias:** la verdad sobre lo que está hecho es `main` + las PRs de GitHub; `.ai/` es contexto de trabajo y se puede reconstruir desde ahí.

## D-011 · Idiomas (2026-10-21)
- **Decisión:** código, identificadores y commits en inglés; UI, mensajes a la usuaria y documentación de trabajo (`docs/ai/`) en español.
- **Modificada por D-084 (2026-12-23):** la interfaz admite varios idiomas, con el español por defecto.

## D-012 · Respetar la arquitectura actual del backend, sobre todo la autenticación (2026-10-21)
- **Contexto (Yago):** el backend lo diseñó y escribió Yago casi sin IA y le tiene aprecio, especialmente a la autenticación: `JwtUtil`, `JwtAuthFilter`, `AuthService`, `AuthController`, `CookieUtil`, el refresh por cookie httpOnly, el access token en memoria del frontend y `WebSocketJwtInterceptor`.
- **Decisión:** se **extiende** lo que hay, no se sustituye. Los arreglos se hacen dentro de las clases y flujos existentes, con cambios mínimos y en el estilo de Yago. No se introducen frameworks alternativos (Spring Authorization Server, OAuth2 Resource Server, Keycloak…) ni se reescriben módulos que funcionan.
- **Consecuencias:** cualquier cambio **estructural** en la autenticación (otro tipo de token, otras clases, otro flujo) se propone primero en la descripción de la PR o en una PR `docs/` y no se implementa sin el OK explícito de Yago. Lo mismo aplica, en menor grado, al resto del backend: preferir el arreglo local al refactor.

## D-013 · Servidor solo en la LAN de casa (2026-10-21)
- **Contexto:** el servidor privado no es accesible desde internet; está en la red local de Yago, y el runner self-hosted y Claude trabajan en esa misma máquina.
- **Decisión (Yago, 2026-10-21):** no hay dominio ni TLS público. Para HTTPS se usará **Tailscale** (certificados válidos vía MagicDNS + `tailscale serve`, acceso también desde fuera de casa y para las testers invitadas). Tailscale no necesita abrir puertos en el router (solo conexiones salientes, funciona tras CG-NAT con relés DERP); Yago tuvo problemas con su router/ISP, así que T07 **verifica primero** que funciona. Plan B: CA local con mkcert.
- **Consecuencias:** la cookie `Secure` es configurable (T03) y por defecto `false` mientras no haya HTTPS. Las testers de la demo necesitarán acceso a la red (VPN/Tailscale) o habrá que exponerlo; se decidirá antes de T25.

## D-014 · Los datos de la BD del servidor son desechables (2026-10-21)
- **Contexto (Yago):** no hay datos reales; existe un archivo con datos de ejemplo cargados como base, pero si se pierden no importa.
- **Decisión:** las migraciones (T02, T05) y el upgrade de Postgres (T08) pueden recrear la BD desde cero en lugar de migrar datos con cuidado. Aun así, se mantiene la disciplina de migraciones (cuando haya datos reales, deberá funcionar igual).
- **Consecuencias:** se localiza el archivo de datos de ejemplo del servidor y se convierte en un seed versionado y reproducible (`scripts/seed/`, sin datos personales reales) dentro de T02.

## D-015 · Libertad para mejorar la interfaz (2026-10-21)
- **Decisión (Yago):** Claude puede proponer mejoras visuales y de UX.
- **Consecuencias:** las mejoras de UI van en **PRs propias** (`feat(ui)`/`refactor(front)`), nunca mezcladas con PRs funcionales. Las pantallas nuevas deben ser coherentes con un sistema de diseño común (T29). Mobile first. No se cambia la identidad (logo, nombre) sin consultar.

## D-016 · El servidor es una Raspberry Pi 5 (2026-10-21)
- **Contexto:** la app desplegada, el runner self-hosted y Claude Code con sus agentes corren en la misma Raspberry Pi 5 (ARM64, RAM limitada y compartida).
- **Decisión:**
  - Toda imagen Docker nueva debe tener variante **linux/arm64** (verificarlo antes de añadirla).
  - Límites de memoria explícitos en el compose (JVM con `MaxRAMPercentage`, Postgres ajustado a la RAM disponible).
  - **Agentes en paralelo: máximo 2**, y el segundo solo si hay margen de memoria (WORKFLOW §10). Empezar con 1 y medir.
  - Las pruebas de carga (T28) se lanzan **desde otra máquina** (el portátil), no desde la Pi.
- **Consecuencias:** la Pi es el entorno de la demo, no el de producción a escala; los objetivos de rendimiento se fijan para la demo (D-017) y el diseño sigue pensando en escalar después (hosting).

## D-017 · Alcance de la demo privada (2026-10-21)
- **Decisión (Yago):** de 20 a 50 testers, **sin fecha**: prima la calidad sobre la velocidad.
- **Consecuencias:** objetivos de T28 para la Pi: 100 usuarias virtuales concurrentes con p95 < 500 ms en REST y entrega de mensajes < 1 s, con margen sobre las 50 reales. No se recorta alcance para llegar antes.

## D-018 · Mensajes privados abiertos por defecto (2026-10-21) ⚠
- ⚠ **Matizada por D-083 (2026-12-22):** «Todas» sigue siendo el valor por defecto, pero las desconocidas llegan como solicitud.
- **Decisión (Yago):** `dm_policy` por defecto = `EVERYONE` (T13). Cada usuaria puede restringirlo en Ajustes; la seguridad se apoya en bloquear (T13) y denunciar (T23).

## D-019 · La plataforma será internacional (2026-10-23)
- **Decisión (Yago):** habrá eventos y usuarias en todo el mundo. Regla de zonas horarias: **la hora pertenece al lugar del evento**.
- **Consecuencias:**
  1. Al crear un evento, la zona por defecto es la del navegador de la organizadora (no `Europe/Madrid` fijo).
  2. Selector de zona IANA con buscador, en un apartado "Avanzado" del formulario.
  3. El backend valida con `ZoneId` y **nunca acepta desfases fijos** (`+02:00`); solo identificadores IANA.
  4. Al mostrar: hora local del evento y, si la zona de quien lo ve es distinta, también la suya.
  5. Deducir la zona a partir del punto del mapa queda para **después de la demo** (memoria de la Pi).
  6. En general: **nada de supuestos solo-España** en zonas horarias, formatos de fecha/número ni unidades (km/m ↔ mi/ft…). Textos y formatos pasan por `Intl` con la configuración regional de la usuaria; las unidades se guardan en SI y se formatean al mostrar. La traducción de la interfaz a otros idiomas es un tema aparte (no decidido).
- **Implementación:** PR `fix(events): time zone selector and clearing optional fields` (ver T15/T16).

## D-020 · PATCH: `null` explícito vacía, campo ausente no cambia (2026-10-23)
- **Decisión (Yago):** en los `PATCH` de la API, un campo con `null` explícito **vacía** el valor (si es opcional) y un campo ausente significa **sin cambios**. Se documenta en `docs/api-contract-v1.json`.
- **Consecuencias:** los DTO de actualización deben distinguir "ausente" de `null` (p. ej. `JsonNullable` o un mapa de campos presentes). Empieza por eventos; el resto de PATCH se alinea cuando se toquen.

## D-021 · Identificadores: `bigint` interno + `public_id` UUID v7 hacia fuera (2026-10-24)
- **Contexto (Yago):** se busca la mejor práctica en seguridad y rendimiento; perder los datos actuales no importa (D-014).
- **Decisión:** la clave primaria de todas las tablas sigue siendo `bigint` (índices y FK pequeños, joins rápidos, menos escritura en la microSD, y se respeta la arquitectura de Yago, D-012). Todo recurso que se exponga en la API, en URLs o en eventos de WebSocket tiene además una columna **`public_id uuid` (v7, ordenado por tiempo) única y no nula**, y **solo ese id sale hacia fuera**. Usuarias por `username` y comunidades por `slug` siguen como están. No se migran las PK a UUID: cuesta rendimiento sin añadir seguridad.
- **Consecuencias:**
  - Nada se puede enumerar (`/events/124`, `/events/125`…) ni revela volúmenes de negocio (usuarias, eventos, mensajes), lo que importa de cara a las marcas.
  - La defensa principal sigue siendo la **autorización por recurso** en cada petición; el UUID es una capa extra.
  - Un **test de arquitectura en la CI** impide que un DTO de respuesta exponga el `Long id` interno.
  - Los **cursores de paginación son opacos** (no se expone el id interno ni el orden real). T30c los codifica (base64url) y los valida contra la BD y los permisos; **no van firmados** (Yago, 2026-10-27: no por ahora). Si algún día un cursor lleva filtros o permisos dentro, habrá que firmarlos (HMAC con secreto en `.env`).
  - Postgres 17 no genera UUID v7 de forma nativa: se generan en Java al crear la entidad (`@PrePersist` o generador de Hibernate si lo soporta la versión).
  - **Todo recurso nuevo que se exponga nace con `public_id`.** Implementación de lo existente: **T30**.

## D-022 · Grupos, bloqueos, límites y moderación: ajustes de Yago (2026-10-28)
- **Decisión (Yago):**
  1. Los **administradores de un grupo de chat** pueden expulsar o degradar a otra administradora, salvo a la creadora (T12).
  2. El **`dm_policy` se aplica también al añadir a alguien a un grupo** y al crear un grupo con participantes; un **bloqueo en cualquier dirección lo impide siempre**. Mismo código y mensaje que en los privados, sin revelar el bloqueo (T13).
  3. **Límites por usuaria**, generosos y configurables: ~30 ediciones de evento/hora, 10 grupos creados/día, 100 follows/hora, con `429` y `Retry-After`. Las notificaciones de una actora bloqueada se ocultan al leer, sin borrarlas. Cooldown de 24 h de `NEW_FOLLOWER` aceptado (T18).
  4. **Cooldown de 7 días** (configurable) tras rechazar una solicitud de unión; **una moderadora no puede readmitir a quien expulsó la propietaria** (T19).
  5. **Expulsiones anteriores a V14** sin entrada en el registro de moderación cuentan como hechas por una moderadora (lectura permisiva: las puede readmitir cualquier moderadora). Aceptado por Yago (2026-10-28); los datos son desechables (D-014).
  6. **Bloqueo en grupos compartidos** (Yago, 2026-10-29): se mantiene; siguen juntas en el grupo y los participantes no se filtran. En el frontend, los mensajes de una usuaria que yo he bloqueado salen plegados como «Mensaje de una usuaria bloqueada · Ver» (solo para quien bloquea, resuelto en cliente).
     - **Matiz (2026-12-08, BUG-148; Yago lo dejó a nuestro criterio):** se pliega **solo para quien bloquea**, nunca para la bloqueada. Se valoró plegar en las dos direcciones, pero `security-reviewer` (PR #437) vio que así la bloqueada se enteraría del bloqueo, y además podría sacar por la API, recorriendo el historial de una comunidad, la lista de quién la ha bloqueado. Eso choca con D-022.2 (no revelar el bloqueo). El servidor marca `blockedByMe` por lectora, en directo y en el historial, solo en grupos. Tampoco hay banner de esos mensajes, y por eso se quitó `fromBlocked` (T55b; BUG-163): iba en las dos direcciones y le revelaba el bloqueo a la bloqueada, que ahora recibe la misma copia que sin bloqueo. En los chats privados no se pliega nada.
- **Consecuencias:** detalles y propiedades en las secciones "Decisiones de Yago (2026-10-28)" de T12, T13, T18 y T19. Los límites por usuaria van en `UserActionLimiter`; futuros límites del mismo tipo (T20+) deben usarlo.

## D-023 · Visibilidad en perfiles ajenos y en Inicio (2026-10-28)
- **Matizada por D-072 (2026-12-02):** la lista de quedadas a las que **ha ido** (pasadas, con asistencia confirmada) la ven ella y sus amigas (seguimiento mutuo); el número, todas. Su asistencia a quedadas **futuras** sigue sin mostrarse nunca.
- **Decisión (Yago):** en el perfil de otra usuaria se muestran **solo** (a) las quedadas que **organiza** y que **quien mira puede ver**, y (b) sus **comunidades públicas**. **Nunca** su asistencia a quedadas futuras (revelaría dónde y cuándo estará). El filtro «de quienes sigo» de Inicio aplica **las mismas reglas de visibilidad**.
- **Consecuencias:** los endpoints de T31b filtran por visibilidad en la consulta (no en memoria), paginan, respetan bloqueos (D-022) y llevan tests de que no se filtran quedadas o comunidades privadas. El rol de moderación en comunidades (propietaria/moderadora) es público a propósito (T20).

## D-024 · Búsqueda de lugares con Photon (OpenStreetMap) (2026-10-28)
- **Contexto:** al crear una quedada, Yago quiere escribir el lugar («vialia») y elegirlo de una lista que lo marque en el mapa. Google Places exige clave con facturación y prohíbe mostrar sus resultados sobre un mapa que no sea de Google, lo que chocaría con D-005.
- **Decisión (Yago):** autocompletado con **Photon** (geocodificador de komoot sobre datos de OSM), llamado desde el navegador, sin clave. Los resultados se ordenan cerca del punto marcado o de la zona que se ve en el mapa. El nombre del lugar sigue siendo texto libre: la sugerencia es una ayuda.
- **Consecuencias:** la instancia pública `photon.komoot.io` es de uso razonable y sin garantías; vale para la demo. Con tráfico real, autoalojar Photon o pasar a un proveedor (MapTiler, Geoapify…), cambiando solo `places.service.js`. Atribución a OpenStreetMap visible bajo las sugerencias.
- **Referencia de ubicación:** las sugerencias se ordenan cerca del punto marcado, de la zona ampliada del mapa o, en su defecto, de la ciudad del perfil (localizada en segundo plano al abrir el formulario). El botón «Usar mi ubicación» pide permiso al navegador solo cuando ella lo pulsa (requiere HTTPS).
- **Pendiente (Yago, 2026-10-28):** la instancia pública es lenta: **1,2-1,6 s por búsqueda**, casi todo tiempo de servidor (medido). Se acepta para la demo, pero conviene migrar a una opción mejor: Geoapify (~0,2-0,3 s, 3.000 peticiones/día gratis) o MapTiler (100.000/mes, y sirve también para los tiles de D-005), con la clave en una variable `VITE_` restringida al dominio, o Photon autoalojado.

## D-025 · Publicaciones, visibilidad, cuentas y correo: respuestas de Yago (2026-10-29)
- **Quién publica:** en una comunidad, **solo la propietaria y las moderadoras**; una miembro recibe 403. En su propio perfil publica cualquier usuaria. El botón «Publicar» de la comunidad solo lo ven propietaria y moderadoras (T22b).
- **Quién ve:** comunidad pública → cualquier usuaria con sesión; privada → solo miembros (no baneadas). Perfil personal como Instagram: público lo ve cualquier usuaria con sesión (hasta T23 todos lo son); con T23, uno privado solo lo ven seguidoras aceptadas. Bloqueos respetados en ambas direcciones. Las publicaciones de quien se va de la comunidad siguen visibles; borran la autora, la propietaria y las moderadoras.
- **Interacción (T22a2):** en publicaciones de comunidad, las miembros pueden dar like y comentar; las no miembros solo ven; una silenciada puede dar like pero no comentar. En publicaciones de perfil, like y comentarios para quien pueda verlas.
- **Explorar:** muestra fotos de comunidades públicas y de perfiles públicos.
- **Perfil privado (T23):** a quien no la sigue le muestra nombre, avatar, bio, recuentos y botón Seguir (envía solicitud); ni publicaciones, ni quedadas que organiza, ni comunidades.
- **Suspensión (T23):** número libre de días, con atajos de 1, 7 y 30.
- **Correo (T24):** Resend (plan gratuito) por SMTP genérico, variables `MAIL_*`. Sin dominio verificado todavía: con `MAIL_HOST` vacío los correos se escriben en el log.
- **Borrar cuenta (T24):** 14 días de gracia con la cuenta desactivada y oculta; si vuelve a entrar, la recupera; después, borrado definitivo.
- **Cuentas sin verificar:** límites propuestos en T24, apagables por configuración mientras no haya correo real.
- **Forma de trabajar (preferencia fija):** sin trabajo que no dependa de la revisión de Yago, o con el límite WIP alcanzado, `/end-session` y parar. Nada de `ScheduleWakeup` de espera ni comprobar periódicamente si se ha mergeado; Yago avisa cuándo seguir.


## D-026 · Moderación dentro de la comunidad: la propietaria y las moderadoras lo ven y borran todo, aunque haya bloqueo (2026-10-29)
- **Decisión (Yago):** dentro de su comunidad, la propietaria y las moderadoras (que no estén baneadas) ven y pueden borrar **todas** las publicaciones y comentarios, aunque haya un bloqueo entre ellas y quien los escribió, **en cualquier dirección** (D-022). Moderar es su responsabilidad y un bloqueo personal no la deja ciega.
- **Fuera de moderar, el bloqueo funciona como hasta ahora:** Inicio, perfiles, mensajes, notificaciones, Explorar y las acciones de participar (dar like, comentar) siguen ocultando lo de la usuaria bloqueada o que te bloqueó.
- **Consecuencias:** `PostQueryRepository` aplica la excepción solo en el muro de la comunidad y al abrir/borrar una publicación (`moderating`), y en la lista de comentarios para quien modera. Una miembro que no es del equipo de moderación no gana nada: sigue sin ver lo de quien bloqueó o la bloqueó. Aplica a T22a1 (ver y borrar publicaciones en la comunidad, #132) y T22a2 (comentarios).

## D-027 · En una publicación de perfil, su autora borra cualquier comentario (2026-10-29)
- **Decisión (Yago):** en una publicación de **perfil**, la autora de la publicación (dueña del perfil) puede borrar **cualquier** comentario en ella, como en Instagram. En las de **comunidad** siguen pudiendo la propietaria y las moderadoras (D-026) y, en ambos casos, la autora del comentario.
- **Bloqueo:** a diferencia de D-026, esto **no** salta el bloqueo: si hay bloqueo (en cualquier dirección) entre la dueña y quien comentó, el comentario le queda oculto y borrarlo responde 404, como cualquier otra cosa oculta por un bloqueo.
- **Consecuencias:** `canDelete` de `CommentDto` es `true` para la dueña en las publicaciones de su perfil (el front solo debe mostrar «Eliminar» según `canDelete`). Una usuaria que no es la autora del comentario ni la dueña ni equipo de moderación sigue recibiendo 403. Cierra la pregunta abierta de T22a2.

## D-028 · Responsable del tratamiento y principios de monetización con marcas (2026-11-03)
- **Completada por D-058 y D-073 (2026-12-02):** los principios de publicidad pasan también a la [guía de producto](GUIA-2026-12-02-producto.md) §2, y «Datos para las marcas» se concreta: solo agregados por campaña o por mes, umbral 5 («< 5»), solo asistencias confirmadas y «Veces que se vio el código» en lugar de canjes.
- **Responsable (Yago):** la asociación sin ánimo de lucro **Asaltamontes Female** (CIF G13821590, C/ Combro 11 bajo, Coruxo, 36331 Vigo), ya durante la demo. Contacto de privacidad: `asaltamontesfemaleclub@gmail.com`. Yago desarrolla y aloja la app por encargo suyo: es **encargado del tratamiento** (hace falta un acuerdo de encargo entre ambos, fuera del repo). Sustituye la Q3 de T25 (Yago como persona física).
- **Usuarias ≠ socias:** usar la app no te hace socia de la asociación, ni la app gestiona socias. Los textos hablan siempre de «usuarias».
- **Edad mínima:** se mantiene en 16 años, también con publicidad.
- **Formatos de promoción previstos (después de la demo):** perfiles de marca, anuncios en el feed, quedadas o retos patrocinados y ventajas o descuentos para usuarias.
- **Sin segmentación con datos personales:** la publicidad se muestra igual a todas o por contexto (comunidad, quedada), nunca según perfil, ubicación o actividad. Así no hace falta consentimiento para publicidad y el aviso de cookies sigue siendo informativo. Si algún día se segmenta o se mete analítica o píxeles de terceros, hará falta consentimiento previo con «Aceptar» y «Rechazar» igual de visibles, y la app debe funcionar igual si se rechaza.
- **Identificación de la publicidad (LSSI art. 20):** todo contenido pagado lleva la etiqueta «Publicidad» y el nombre de quien lo paga.
- **Sectores no admitidos** (hay usuarias de 16 y 17 años): alcohol, apuestas, tabaco y vapeo, productos adelgazantes, cirugía estética y otros que la asociación añada.
- **Colaboraciones pagadas de usuarias: no permitidas.** Ninguna usuaria publica contenido de una marca a cambio de dinero, producto o ventajas (normas de la comunidad, BUG-93).
- **Datos para las marcas: sin decidir.** Mientras tanto, solo cifras agregadas (impresiones, clics, asistentes), nunca datos de una usuaria concreta. Compartir contactos exigiría un consentimiento expreso y separado por cada acción (p. ej. un sorteo).
- **Política de patrocinios y textos de monetización:** no se escriben durante la demo, porque los textos legales solo describen lo que la app hace de verdad. Se hacen en T34, con revisión jurídica antes de abrir la app al público.

## D-029 · La demo se sirve desde un VPS público con dominio y HTTPS (2026-11-03)
- **Contexto:** con Tailscale (D-013), cada corredora tendría que instalar una VPN para entrar. La Pi comparte 4 GB de RAM (con swap en uso), la microSD y la conexión de casa con el runner y los agentes.
- **Decisión (Yago):** la demo va en un **VPS ARM64 de Hetzner (CAX21, UE)** en **`app.asaltamontesfemale.com`** (el dominio raíz es la web de la asociación y no se toca) con HTTPS (Let's Encrypt, Caddy delante de nginx). **Sustituye a D-013** para producción. La **Pi sigue con el despliegue automático** de cada merge a `main`, ahora como **entorno de pruebas** (staging) y máquina de los agentes. **El VPS se despliega a mano** (Yago, 2026-11-03): Yago entra por SSH, hace `git pull` de `main` y levanta la versión cuando lo considera, con un script del repo. No hay runner de GitHub en el VPS.
- **Reparto:** Yago crea y mantiene el VPS, el DNS y las cuentas ([`PRODUCTION_SETUP.md`](PRODUCTION_SETUP.md)). El agente prepara en PRs todo lo del repo ([T07c](tasks/T07c-public-vps.md)) y no tiene acceso al VPS.
- **Consecuencias:**
  - `deploy.yml` no cambia: sigue desplegando en la Pi. Producción va por detrás de `main` lo que Yago decida.
  - El VPS no necesita credenciales de GitHub: el repo es público y se clona por HTTPS en solo lectura.
  - Cookies `Secure`.
  - El rate limit toma la IP real detrás del proxy (BUG-041).
  - Las copias externas van cifradas (restic) a un almacenamiento fuera del VPS. T25e queda sustituida por T07c3, en lugar del USB en la Pi.
  - Hetzner pasa a ser encargado del tratamiento y figura en la política de privacidad.
  - El VPS empieza con la BD vacía (los datos de la Pi son de prueba, D-014).
  - Se mantiene arm64 (D-016) para que las imágenes sean las mismas en la Pi y en el VPS.

## D-030 · Cada usuaria puede borrar sus propios mensajes (2026-11-04)
- **Decisión (Yago):** la autora de un mensaje lo puede borrar en cualquier chat (privado, grupo, comunidad, quedada), para todas las participantes, desde el menú del mensaje (mantener pulsado). La moderación de comunidades sigue con su jerarquía (T20c/T20e).
- **Consecuencias:** el resto ve «Mensaje eliminado» (no «por moderación»). Las denuncias ya guardan una copia del texto (`reports.content_snapshot`), así que borrar no elimina la prueba de una denuncia hecha. Borrar uno propio no se registra en el log de moderación. Tarea: T29ad.
- **Sin registro interno de los borrados propios (Yago, 2026-11-05):** el security-reviewer de T29ad señaló que con «enviar y borrar» una acosadora puede borrar su mensaje antes de que lo denuncien. Yago descarta por ahora un registro interno de esos borrados, porque añade complejidad y no hace falta para la demo. Se replantea solo si aparece un caso real.

## D-031 · Caché de datos en el frontend con TanStack Query, usada con criterio (2026-11-04)
- **Contexto:** cada pantalla pide sus datos al montarse y los pierde al salir. Las acciones no se reflejan en otras pantallas (seguir, publicar…) y navegar repite peticiones (perfil propio, feed).
- **Decisión (Yago):** **TanStack Query** como capa de datos del frontend, migrada por partes (T36). **Condición de Yago: que nunca impida volver a pedir lo que puede tener contenido nuevo.** El feed, las notificaciones, los chats y el detalle de una quedada se refrescan siempre al entrar y al volver a la app, mostrando mientras tanto lo que ya había. Solo lo que cambia poco se reutiliza durante unos minutos, y cualquier acción que lo toque lo invalida.
- **Consecuencias:** dependencia nueva con versión fija. Un mapa de invalidaciones por acción, con test. El WebSocket escribe en la caché. Al cerrar sesión se borra toda la caché.

## D-032 · Las publicaciones de comunidad las firma la comunidad (2026-11-04)
- **Matizada por D-052.7 (2026-11-30):** en el Muro, los avisos firmados por la comunidad solo los publican las capitanas (propietaria y moderadoras).
- **Decisión (Yago):** una publicación en una comunidad se muestra con la foto, el nombre y la verificación de la comunidad, sin la autora. La autora se guarda (`posts.author_id`) y la ven **solo el equipo de esa comunidad** («Publicado por @usuaria») y la moderación de la app en el panel. La API no la envía a nadie más.
- **Consecuencias:** T38. Cambia el contrato de `PostDto` (`author` puede ser `null`) y `Community` gana `imageUrl`. Tarea de datos personales: pasa por `security-reviewer`.
- **Bloqueos (Yago, 2026-11-05, revisión de seguridad de T38a):** un bloqueo ya no oculta las publicaciones de comunidad. Si las ocultara, bloquear a una moderadora mostraría cuáles escribió ella. El bloqueo sigue ocultando las publicaciones de perfil, los comentarios, los mensajes y el perfil. Esto acota D-022 y D-026 en lo que toca a las publicaciones.
- **Borrado de cuenta (Yago, 2026-11-05):** las publicaciones de comunidad se quedan cuando su autora borra la cuenta, porque son de la comunidad. Tarea T38c.

## D-033 · Chats en los que solo escribe la moderación (2026-11-04)
- **Decisión (Yago):** modo «Solo la moderación puede escribir» en los chats de **comunidad** (lo activan la propietaria y las moderadoras), **grupo** (las admins) y **quedada** (la organizadora). El resto lee.
- **Consecuencias:** T37. Columna `conversations.write_mode` (`ALL`/`STAFF`), comprobación en el servidor al enviar y en el compositor; cambia permisos (`security-reviewer`).
- **Detalles (revisión de seguridad de T37a, 2026-11-05):** una moderadora silenciada no cuenta como equipo: no puede escribir, así que tampoco puede activar el modo. En un chat de comunidad, el mensaje de sistema dice «la moderación» sin decir quién (el registro de moderación guarda a la autora). Cada cambio llega a todo el chat, así que tiene un límite por usuaria (20 por hora).

## D-034 · Editar mensajes propios durante 15 minutos (2026-11-06)
- **Decisión (Yago):** la autora puede editar el texto de sus mensajes en cualquier chat durante **15 minutos** desde que lo envió, desde el menú del mensaje (mantener pulsado). El mensaje muestra «Editado» junto a la hora. Como WhatsApp.
- **Consecuencias:** T41 (a futuro, sin fecha). Solo texto, solo la autora (la moderación no edita mensajes ajenos, borra). Las denuncias ya guardan la copia del texto (`reports.content_snapshot`), así que editar no borra la prueba de una denuncia hecha.

## D-035 · Push en la PWA para la beta; apps de tienda con Capacitor después (2026-11-09)
- **Sustituida en parte por D-037 (2026-11-09):** la app nativa se hace con React Native/Expo, no con Capacitor. Siguen valiendo el `PushSender` por canal y las suscripciones por dispositivo.
- **Contexto (Yago, 2026-11-09):** con la PWA instalada no llegan avisos con la app cerrada. Además, el teclado de iOS muestra encima de las sugerencias la barra de formulario de Safari (flechas ↑ ↓ para saltar de campo y «Listo») en todos los campos, y no se siente nativo. Esa barra la pone iOS a cualquier web, PWA instalada incluida: no se puede quitar con HTML, CSS ni JS.
- **Decisión (Yago):**
  1. **Beta:** notificaciones push en la PWA con **Web Push estándar** (VAPID, sin servicios de terceros). Es **prioridad para abrir la beta**: [T42](tasks/T42-web-push.md).
  2. **Después de validar la beta:** apps en App Store y Google Play **envolviendo el mismo frontend con Capacitor**, con push nativo (APNs/FCM) y plugins nativos (teclado sin barra de formulario, barra de estado, compartir…): [T43](tasks/T43-mobile-app-expo.md). No antes de que Yago dé la beta por validada.
  3. **Descartado por ahora:** React Native/Expo y apps nativas puras (Swift/Kotlin). Obligan a reescribir y mantener otro frontend; un desarrollador solo no puede con dos. Solo se replantea si con Capacitor la sensación de web sigue siendo un problema real.
- **Consecuencias:**
  - En el backend, el envío push va detrás de una interfaz (`PushSender`) con una implementación por canal (Web Push en T42; APNs/FCM en T43). La lógica de a quién avisar, cuándo y con qué texto se escribe una vez y no cambia al añadir las apps.
  - Las suscripciones se guardan por dispositivo, con su canal, para que una usuaria pueda tener la PWA y la app a la vez.
  - En iPhone, Web Push solo funciona con la PWA **instalada** desde Safari (iOS 16.4 o posterior) y tras pulsar un botón que pida el permiso. La hoja «Instalar app» (T26) pasa a ser parte del alta de la beta.
  - La barra ↑ ↓ «Listo» del teclado de iOS **no se registra como bug**: es del sistema y se resuelve en T43 (`Keyboard.setAccessoryBarVisible(false)`).
  - T43 trae costes y cuentas de Yago: Apple Developer Program (99 $/año), Google Play Console (25 $ una vez) y la revisión de Apple (riesgo de rechazo por «web envuelta», que se mitiga con funciones nativas reales).

## D-036 · Registrarse con Google pasa por el formulario de registro (2026-11-09)
- **Contexto (Yago, PR #284):** entrar con Google en Inicio/Login con un email sin cuenta daba un callejón sin salida (BUG-112). Pedir los términos en una hoja antes de abrir Google no convenció.
- **Decisión (Yago):** la primera vez que alguien entra con Google **no se crea la cuenta directamente**. Pasa por el formulario de registro normal (sin la opción de Google), con los campos rellenados desde Google a modo de plantilla; ahí pone el código de invitación (si el modo es `INVITE_ONLY`) y acepta los términos, y solo entonces se crea la cuenta.
- **Consecuencias:** cambio aditivo en la autenticación (D-012): `POST /auth/google` no crea cuentas y devuelve un «registro pendiente» con un token firmado de 15 minutos; `POST /auth/google/complete` las crea con las mismas reglas que `/auth/register`. Como el código OAuth de Google es de un solo uso, el token firmado es lo que viaja entre los dos pasos. Pasó por `security-reviewer`.

## D-037 · App móvil nativa con React Native (Expo); la web queda como apoyo (2026-11-09)
- **En pausa por D-051 (2026-11-30):** la PWA recibe funcionalidades nuevas hasta cerrar la Fase 1 del brief; T43 y T44, en pausa. Al cerrar la Fase 1 se decide si se retoma.
- **Modificada por D-040 (2026-11-16):** los avisos llegan primero por Web Push en la PWA; la app de React Native sigue siendo el plan para las tiendas, sin fecha.
- **Contexto (Yago, 2026-11-09):** Asaltamontes es una app para el móvil; nadie la va a usar de verdad en un navegador. Envolver la web con Capacitor (D-035) mantiene la sensación de web. Si de todos modos hay que pasar por las tiendas, compensa que la app sea nativa de verdad.
- **Decisión (Yago):**
  1. La app principal será **React Native con Expo** (EAS Build para compilar iOS sin Mac, EAS Update para arreglos de JS sin pasar por revisión): [T43](tasks/T43-mobile-app-expo.md). **Sustituye a Capacitor** (D-035 punto 2) y retira el descarte de React Native (D-035 punto 3).
  2. **La demo sale con la PWA tal como está.** No se espera a la app: lo que hay que validar es si las corredoras la usan.
  3. **Desde ahora, la PWA solo recibe arreglos** (bugs y lo que impida usarla en la demo). Las rondas de pulido de interfaz que no hayan empezado se revisan con Yago caso a caso antes de hacerlas. Lo que se aprende de diseño (`DESIGN.md`) se aplica en la app.
  4. **Orden:** primero el backend que sirve a las dos (autenticación para clientes móviles [T44](tasks/T44-mobile-auth.md); dispositivos y envío de push genérico, T42a–b), después la app por lo esencial (acceso, chat, notificaciones), y a las testers por TestFlight y prueba interna de Google Play en cuanto lo tenga. La PWA sigue funcionando en paralelo.
  5. **Cuando la app iguale a la PWA**, la PWA se congela y la web se queda en lo mínimo: páginas legales (las tiendas exigen URL de la política de privacidad), páginas de destino de los enlaces de los correos (verificar email, restablecer contraseña, cambio de email) para quien no tenga la app, ficheros de enlaces universales (`apple-app-site-association`, `assetlinks.json`) y **panel de administración y moderación** (más cómodo en ordenador).
- **Consecuencias:**
  - El backend no cambia de arquitectura: REST + STOMP sirven igual a la app (`@stomp/stompjs` funciona en React Native). Se reutilizan la capa de servicios, el contrato de la API y la lógica de datos (TanStack Query, D-031). La interfaz se reescribe entera.
  - La autenticación se **extiende** para clientes móviles, sin sustituir la de la web (D-012): T44, con el OK de Yago antes de programar y `security-reviewer`.
  - ~~Web Push en la PWA (T42c) pasa a ser **opcional**: solo si la app no llega a las testers cuando se abra la beta.~~ **Sustituido por D-040 (2026-11-16):** T42c es prioritaria.
  - El cuello de botella es la revisión de PRs de Yago: la app se hace por pantallas, en PRs pequeñas y en el orden de prioridades de producto (chat → quedadas → comunidades).
  - Costes de Yago: Apple Developer Program (99 $/año), Google Play Console (25 $ una vez) y cuenta de Expo (plan gratuito al empezar).
  - La barra ↑ ↓ «Listo» del teclado de iOS desaparece con los campos nativos de la app; sigue sin ser un bug de la PWA.

## D-038 · Quedadas (reapuntarse, en curso, bloqueos, lista de espera) y arreglos de autenticación y cuentas (2026-11-12)
- **Matizada por D-052.11 (2026-11-30):** «celebrada» (y la pregunta «¿Fuiste?») usa inicio + duración estimada o 3 h. Las 12 h del punto 2 siguen para la visibilidad «En curso» y el chat.
- **Nota (Yago, 2026-12-17, BUG-194):** se unifica: sin duración ni fin, una quedada dura **3 h en todas partes** (`EventSchedule.DEFAULT_DURATION`: «En curso», listados, estado «Terminada», «¿Fuiste?»). Solo el chat mantiene sus 12 h (`EventChatService.CHAT_DEFAULT_DURATION`) para calcular cuándo se archiva.
- **Contexto (Yago, 2026-11-12):** respuestas a las preguntas abiertas del bug hunt de quedadas (BUG-124, BUG-127, BUG-128, BUG-130) y al lote de bugs de autenticación y cuentas que esperaban su OK (BUG-118, BUG-031, BUG-083, BUG-86, BUG-87).
- **Decisión (Yago):**
  1. **Reapuntarse cuenta como llegar de nuevo** (BUG-127, #316). Quien se sale y vuelve a apuntarse pasa **al final** del orden de llegada: se reinicia `joinedAt`. No hace falta conservar la antigüedad original ni una columna `status_changed_at`.
  2. **Una quedada empezada y no terminada sigue visible** (BUG-128). Sigue saliendo en «Próximas», en el mapa y en todas las listas (Mis quedadas, perfil de la organizadora, comunidad) **hasta su hora de fin**, con la etiqueta «En curso». El filtro pasa a `COALESCE(endsAt, startsAt + duración por defecto) >= ahora` (hoy 12 h, `EventService.DEFAULT_DURATION`), con índice si hace falta y midiendo la consulta.
  3. **Bloqueos en el chat de la quedada** (BUG-130, coherente con BUG-119). Si la organizadora y una apuntada se bloquean, en **cualquier dirección**, a la apuntada se le **cancela la plaza** (sube la siguiente de la lista de espera) y **sale del chat** de la quedada. Entre dos apuntadas que no son la organizadora se aplica lo de los grupos (D-022.6): siguen juntas y los mensajes de la bloqueada salen plegados para quien bloquea. Pasa por `security-reviewer`.
  4. **Lista de espera:** el **número** de personas en espera es público; los **nombres y el orden** solo los ve la organizadora; cada usuaria en espera ve **su propia posición** («Eres la 3.ª en la lista de espera»). El backend **no envía los nombres a nadie más**. Afecta a datos personales: `security-reviewer`.
  5. **Autenticación y cuentas** (BUG-118, BUG-031, BUG-083, BUG-86): **de momento nada de código**. Cada bug lleva una spec corta en su archivo (`## Spec propuesta`), publicada en una PR `docs/`; Yago da el OK **bug a bug**, y entonces se implementan **de uno en uno** y con `security-reviewer`. **BUG-87 espera a T24e**, hasta que Yago avise de que el cliente OAuth nuevo está listo.
- **Consecuencias:**
  - **Punto 1:** BUG-127 se resuelve reiniciando `joinedAt` al reactivar la fila (#316). Los avatares de la tarjeta y `/attendees` ordenan por llegada real.
  - **Punto 2:** la etiqueta «En curso» es de interfaz (el estado de la quedada no cambia). El filtro afecta a `EventSearchRepositoryImpl` y a las consultas de perfil y comunidad; los contratos de las listas no cambian.
  - **Punto 3:** la cancelación de plaza reutiliza el camino de «salir» (promoción de la lista de espera, contadores, aviso a quien sube). El bloqueo se comprueba al bloquear/desbloquear (cancelar plazas ya existentes) y en `EventChatService.open` y `requireCanWrite` (sin chat para quien tenga bloqueo con la organizadora). Entre apuntadas, el plegado es solo de cliente, como en D-022.6.
  - **Punto 4:** esta decisión **sustituye el arreglo de BUG-124 (#311) en el frontend**, que paginaba la lista de espera completa para encontrar la posición propia. La implementación debe **devolver `myWaitlistPosition` en `EventDetailsDto`** (consulta directa por evento y usuaria, no solo para quien está en espera) y **retirar esa paginación** de `EventDetail.jsx`. `GET /events/{id}/attendees?status=WAITLIST` pasa a responder solo a la organizadora (a las demás, sin datos); el número de personas en espera va en el detalle. Cierra el «valorar» de BUG-120.
  - **Punto 5:** los arreglos de BUG-118 y BUG-083 tocan el flujo de entrada (`JwtAuthFilter`, `WebSocketJwtInterceptor`, `AuthService.googleLogin`): se **extienden en el sitio, sin sustituir** nada (D-012) y llevan marca «requiere OK» en su spec. BUG-031 es de frontend y BUG-86 toca el alta y la purga, no el login. Las specs respetan D-022 y D-023 (bloqueos y visibilidad) y D-026 (la moderación ve lo suyo), y D-036 (el alta con Google pasa por el formulario).

## D-040 · Avisos con Web Push en la PWA ya; Capacitor descartado (2026-11-16)
- **Contexto (Yago, 2026-11-16):** hacen falta avisos nativos (mensajes nuevos, quedadas, fotos…). Se planteó volver a Capacitor (D-035) en lugar de React Native (D-037). Condición de Yago: solo cambiar si arregla el problema **sin publicar la app en Android e iOS**, con la app añadida desde el navegador.
- **Decisión (Yago):**
  1. **Capacitor no se usa:** solo sirve publicando en las tiendas (o instalando el APK a mano en Android); a la app añadida desde el navegador no le aporta nada.
  2. **Los avisos llegan por Web Push estándar en la PWA** (VAPID, sin servicios de terceros): [T42](tasks/T42-web-push.md) a–d, **prioritaria** y con el OK de Yago. T42c deja de ser opcional. Es una excepción expresa a «la PWA solo recibe arreglos» (D-037.3).
  3. **React Native (D-037) sigue siendo el plan** para cuando se quiera estar en las tiendas, sin fecha. El backend de push queda listo para añadir el canal `EXPO` sin tocar el resto.
  4. [T44](tasks/T44-mobile-auth.md) (autenticación para la app nativa) **no hace falta** para la PWA: espera a T43.
- **Consecuencias:**
  - Android: avisos en Chrome, Edge y Firefox, instalada o no. iPhone: solo con iOS 16.4+ y la PWA **añadida a la pantalla de inicio desde Safari**, y tras pulsar un botón que pida permiso. La hoja «Instalar app» (T26c) es parte del alta.
  - La barra ↑ ↓ «Listo» del teclado de iOS sigue ahí (solo se quita con app de tienda); no es un bug.
  - Orden: T42a → T42b (solo `WebPushSender`) → T42c → T42d. `security-reviewer` en T42a–c.

## D-041 · Cuenta de administración oculta, creada en el despliegue (2026-11-16)
- **Contexto (Yago, 2026-11-16):** Yago no tiene cuenta de usuaria en la app, pero quiere entrar al panel para saber cómo va el servicio. Hoy un admin es una cuenta normal con rol `ADMIN`, visible en búsquedas y perfiles.
- **Decisión (Yago):**
  1. Tipo de cuenta nuevo **`STAFF`** (`users.account_type`; las demás, `PERSON`), con rol `ADMIN`, **usuario y contraseña propios, sin la identidad de nadie** (email marcador `@staff.invalid`, sin Google).
  2. **Se crea en el despliegue** a partir de `STAFF_ADMIN_USERNAME` y `STAFF_ADMIN_PASSWORD` del `.env` del servidor; nunca desde la web. Cambiar la contraseña = cambiar la variable y redesplegar (cierra sus sesiones).
  3. **Solo sirve para el panel:** el backend le permite únicamente login/refresh/logout, `GET /api/users/me` y `/api/admin/**` (lista blanca), sin WebSocket. **Invisible** para las usuarias: perfil 404, fuera de búsqueda, sugerencias y menciones; las acciones de moderación no la nombran.
  4. Las administradoras reales del futuro siguen siendo cuentas `PERSON` con rol `ADMIN`.
  5. **Segundo factor (TOTP, código de 6 cifras de una app de autenticación al entrar):** no por ahora; T45c queda como opcional, solo si Yago lo pide.
- **Consecuencias:** extensión de la autenticación sin sustituir nada (D-012), con `security-reviewer`: [T45](tasks/T45-staff-admin-account.md). El panel gana «Estado del servicio» y «Usuarias» (cifras ligeras, cacheadas, sin contenido; el email de una usuaria solo en su detalle (confirmado por Yago) y cada consulta de detalle registrada en `admin_audit_log`. La política de privacidad se amplía para cubrir las cifras de uso de conjunto (T46a) y los avisos push (T42c), con los textos aprobados por Yago en cada PR): [T46](tasks/T46-admin-service-dashboard.md). Las métricas técnicas siguen en Prometheus/Grafana (T27).

## D-042 · Escalado: imágenes por versión primero, réplicas con relay STOMP después; ni XMPP ni k3s por ahora (2026-11-16)
- **Contexto (Yago, 2026-11-16):** se planteó k8s/k3s para organizar el despliegue y poder repartir en varios servicios, y un servidor XMPP para el chat, pensando en llegar a unos cuantos miles de usuarias.
- **Decisión (Yago):**
  1. **Primero, imágenes construidas en CI y publicadas en GHCR**, desplegadas por versión en la Pi y en el VPS, con vuelta atrás en un comando: [T47](tasks/T47-ghcr-images.md).
  2. **Escalar = varias réplicas del mismo backend** (monolito modular, D-001). Requisitos, en [T48](tasks/T48-horizontal-scaling-readiness.md) (solo spec hasta que T28 o el crecimiento lo pidan): relay STOMP con **RabbitMQ** (D-007), rate limit compartido (Redis), **ShedLock** para las tareas programadas y media en S3 (D-004).
  3. **Sin XMPP:** obligaría a rehacer el chat (bloqueos, moderación, D-033, D-034, chats de quedada y comunidad) y su integración con la autenticación; el relay STOMP escala el chat actual con poco código.
  4. **Sin k3s/Kubernetes por ahora:** con un solo VPS no da alta disponibilidad y añade consumo y operación. Se replantea con más de un nodo; T47 y T48 dejan la app lista para ello.
- **Consecuencias:** sustituye la línea «Perfeccionar el pipeline» y concreta la de «Redis» de «Después de la demo» del ROADMAP. Las tareas nuevas que guarden estado en memoria deben anotar cómo se comportarían con dos réplicas.

## D-043 · Errores a Sentry cloud (región UE, plan gratuito), sin PII (2026-11-18)
- **Contexto (Yago, 2026-11-18):** el VPS ya despliega por imagen (T47) y la demo va a tener usuarias reales; hace falta enterarse de los errores antes que ellas. Pregunta 1 de [T27](tasks/T27-observability.md).
- **Decisión (Yago):**
  1. **Sentry cloud, región UE, plan gratuito.** Sin autoalojar (inviable en 4 GB) y sin GlitchTip por ahora.
  2. **Sin túnel por nginx:** el `connect-src` de la CSP se abre solo al host de ingest de Sentry (UE).
  3. **Avisos al correo de Yago**; **sin Prometheus en producción** (T27e sigue opcional y apagada).
  4. **Source maps solo si existe el secreto `SENTRY_AUTH_TOKEN`** de GitHub; si no, stacks minificados.
  5. **Una sola imagen para la Pi y el VPS (T47):** el DSN del frontend, el `environment` y el `release` llegan por la configuración de runtime (`/config.js`, T47a), nunca como build args. El `release` es la versión `vX.Y.Z` de la imagen.
- **Consecuencias:** Sentry pasa a ser **encargado del tratamiento** en la política de privacidad (UE, solo datos técnicos, sin datos personales; el texto lo aprueba Yago en la revisión de T27b). Mantiene los principios de T27: `sendDefaultPii=false`, sin Replay, sin tracing, `public_id` como única identidad, filtros con test. Implementación en T27b (backend) y T27c (frontend), con `security-reviewer`.

## D-044 · Respuestas de Yago del 2026-11-18: cuentas, panel y vista previa (2026-11-18)
- **Decisión (Yago):**
  1. **BUG-083, opción A:** entrar con Google en una cuenta con contraseña y sin verificar la marca verificada, **borra su contraseña** y revoca sus sesiones (gancho aditivo en `googleLogin`, D-012).
  2. **T24g (tarea nueva):** las cuentas que solo usan Google pueden **crear una contraseña** desde Ajustes → Seguridad para entrar también con email o usuario y contraseña. Exige una reautenticación reciente con Google (el flujo de T24e), valida como el registro, avisa por correo y revoca las demás sesiones. Aditivo, sin sustituir nada (D-012).
  3. **Panel (T46c):** «Suspender» directo desde el detalle de usuaria (endpoint nuevo que reutiliza la suspensión de T23c2 y queda en el log de moderación); «Reactivar» con confirmación; el buscador `q` no va en la query string de `GET` donde acabe en los logs.
  4. **Vista previa global (T42d):** si la usuaria desactiva la vista previa, se oculta el texto **también en las notificaciones de T18**, no solo en las del chat.
  5. **BUG-133:** el nombre de la cuenta STAFF se reserva en el registro con el mismo mensaje que un nombre no disponible. **BUG-134:** pool pequeño solo en el perfil de test. **BUG-031:** el arreglo de la spec.
  6. **Aplazados:** BUG-118 (se acepta por ahora), BUG-86 (preguntas pendientes). **Botón de Google para STAFF:** no hace falta, el backend ya lo rechaza.
- **Consecuencias:** fichas actualizadas; implementación por PRs separadas en este orden: BUG-134, BUG-031, BUG-133, BUG-083, T24g, panel (T46c), vista previa (T42d).

## D-045 · Fuera el «nivel» de usuaria y de quedada (2026-11-18)
- **Revertida en parte por D-052.2 (2026-11-30):** el nivel vuelve, obligatorio en la quedada y opcional en el perfil, con escalas nuevas. T52 obsoleta.
- **Contexto (Yago, 2026-11-18, probando en iPhone):** el nivel (principiante, intermedio, avanzado) no aporta nada y parece relleno. En el perfil ni siquiera se puede editar.
- **Decisión (Yago):** se quita de toda la interfaz (perfil, formulario, tarjeta y detalle de quedada, filtros) y de las recomendaciones. Las columnas se quedan en la BD sin usarse; borrarlas, más adelante y con su migración. Se hace un repaso de otros datos de relleno, pero **sin quitar nada más hasta que Yago decida con la tabla**.
- **Consecuencias:** [T52](tasks/T52-remove-running-level.md). Las recomendaciones de comunidades pierden la mitad «nivel» de la afinidad de T32g. El API ignora `level` si llega, por los clientes con caché.

## D-046 · Cuándo no se manda un aviso push: solo si lo está viendo (2026-11-18)
- **Complementada por D-071.2 (2026-12-02):** además, como mucho 3 push al día que no sean de chat ni recordatorios de quedadas a las que va (cuando se haga P8).
- **Contexto (Yago, 2026-11-18):** en iPhone no llega ningún aviso. El backend no manda push si la usuaria tiene **cualquier** sesión WebSocket abierta. Sin latidos STOMP, una PWA congelada por iOS sigue contando como abierta hasta una hora, y una web abierta en el portátil anula los avisos del móvil ([BUG-143](bugs/BUG-143-push-suppressed-by-stale-websocket.md)).
- **Decisión:**
  1. «App abierta» quiere decir **visible**: el cliente informa de su visibilidad, y una sesión oculta cuenta como cerrada. Latidos STOMP de 10 s en el servidor.
  2. **Notificaciones** (seguir, me gusta, quedadas…): no hay push si hay una sesión visible, porque ya las ve en la campana.
  3. **Mensajes de chat:** no hay push solo si una sesión visible tiene **ese** chat abierto. Con la app abierta en otra pantalla, el aviso sí llega.
  4. El icono de la PWA muestra el globo con el total de pendientes (Badging API), si el sistema lo soporta.
- **Consecuencias:** [T49](tasks/T49-push-delivery-and-badge.md). La presencia es por instancia (D-007), y T48 tendrá que compartirla entre réplicas. Sustituye a la regla «nadie con la app abierta» de T42b.

## D-047 · Horas del chat y quedadas sin filtro, con las suyas destacadas (2026-11-20)
- **Modificada por D-052 (2026-11-30):** en la Fase 2 del brief, Explorar (mapa + lista) sustituye a Buscar y a Quedadas, y el calendario pasa a ser un filtro de fecha. El punto 1 (chat) sigue en pie.
- **Contexto:** preguntas de T54 y T56b (Yago, revisión del 2026-11-19).
- **Decisión:**
  1. **Chat:** el separador muestra solo el día. El último globo de cada tanda de mensajes seguidos de la misma persona lleva la hora (opción B de [T54](tasks/T54-chat-message-times.md)).
  2. **Quedadas:** sin filtro ni botón. El calendario y el mapa muestran **todas** las quedadas y destacan las suyas (organiza, va o está en lista de espera): punto y pin en turquesa ([T56](tasks/T56-events-past-and-views.md) b). La primera respuesta fue un chip «Mías»; Yago lo cambió al revisar #387.

## D-048 · Con la app visible, los mensajes llegan como banner y no como push (2026-11-20)
- **Contexto:** informe [T55a](tasks/T55-notifications-audit.md). Con la app abierta en otra pantalla, un mensaje salía como aviso del sistema; WhatsApp e Instagram usan un banner dentro de la app.
- **Decisión:** si la usuaria tiene **alguna sesión visible**, aunque sea en otra pantalla, un mensaje de chat no genera push a **ningún** dispositivo. Le llega por WebSocket y la app muestra un banner arriba; con ese chat abierto no hay ni banner. **Sustituye a D-046.3.** El resto de D-046 sigue en pie.
- **Consecuencias:** T55b. Si una sesión «visible» no lo es de verdad, se pierde el aviso; los latidos de 10 s de D-046.1 lo acotan.

## D-049 · Silenciar chats (2026-11-20)
- **Decisión:** se puede silenciar un chat, **sí o no, sin plazos** (Yago al revisar #388; la primera respuesta fue 8 horas, 1 semana o siempre). Se activa:
  - en un grupo, desde **la info del grupo**;
  - en un chat individual, desde **los tres puntos del perfil** de la otra persona.
  
  Un chat silenciado:
  - no manda push ni banner;
  - sigue marcando los no leídos en la lista, pero en gris y con una campana tachada;
  - no cuenta en el contador de la cabecera ni en el globo del icono.
- **Consecuencias:** T55c. Migración con `muted_until timestamptz` por participante: silenciar guarda 9999-12-31, y la columna admite un fin por si vuelven los plazos. Toca push y preferencias: pasa `security-reviewer`.

## D-050 · Notificación de «me gusta» (2026-11-20)
- **Decisión:** los «me gusta» en publicaciones y en comentarios generan notificación en la campana:
  - agrupada como en T40c («A ana y 4 más les gusta tu publicación»);
  - con su interruptor en Ajustes → Notificaciones;
  - con un push como mucho **cada hora** por publicación o comentario y destinataria. Es la propuesta del límite: avisa del primero sin llenar la bandeja si una publicación se hace popular; la campana sigue al día;
  - quitar el «me gusta» no borra la notificación ya creada (propuesta aplicada en T55e; Yago lo confirma al revisar la PR);
  - solo notifica un «me gusta» nuevo: repetirlo es idempotente y no avisa, y darse «me gusta» a una misma tampoco.
- **Consecuencias:** T55e. Contesta la pregunta 1 de [T50](tasks/T50-comment-likes.md). Toca push y preferencias: pasa `security-reviewer`.

## D-051 · La PWA vuelve a ser la plataforma activa hasta cerrar la Fase 1 del brief (2026-11-30)
- **Modificada por D-074.6 (2026-12-02):** la decisión sobre React Native se toma al cumplir la **puerta A** (asistencia ya medida), no «al cerrar la Fase 1».
- **Contexto:** el brief de producto del 2026-11-30 ([`BRIEF-2026-11-30-quedadas.md`](BRIEF-2026-11-30-quedadas.md), D-052) pide que las Fases 1–3 funcionen en web móvil. D-037 había dejado la PWA solo para arreglos.
- **Decisión (Yago):** la PWA vuelve a recibir funcionalidades nuevas **hasta cerrar la Fase 1**. T43 y T44 quedan **en pausa**. Al cerrar la Fase 1 se decide si se retoma React Native.
- **Motivos:** la beta de 20–30 usuarias usa hoy la PWA, el ciclo se valida antes ahí, y el enlace público de quedada (V-5) necesita web de todas formas.
- **Consecuencias:** sustituye a D-037 puntos 3 a 5 mientras dure. Lo que se haga debe poder migrarse a nativo: lógica en servicios y hooks, nada de dependencias exclusivas del navegador en el núcleo, y contratos de API que sirvan igual a la app (D-037, «Consecuencias»).

## D-052 · El brief de quedadas es la referencia del producto; respuestas de Yago al análisis de diferencias (2026-11-30)
- **Modificada por D-080 (2026-12-10):** el punto 3 queda sin efecto. Hasta el 8M solo se entra con código de invitación, y desde entonces el registro es abierto.
- **Modificada por** D-053 (puntos 10 y 15), D-056 (punto 17), D-059 (quedada personal «Solo amigas»), D-064 (zona de comunidad: lista de zonas de la administración en lugar de C-5) y D-067 (punto 4: sin sesión, quién organiza solo si es una comunidad oficial). **Completada por D-058** (guía de producto del 2026-12-02).
- **Contexto:** Yago entregó un brief que pone la quedada en el centro de la app ([`BRIEF-2026-11-30-quedadas.md`](BRIEF-2026-11-30-quedadas.md)). El análisis de diferencias está en [`BRIEF-GAP-ANALYSIS.md`](BRIEF-GAP-ANALYSIS.md).
- **Decisión (Yago):**
  1. **El brief manda** sobre decisiones, tareas y `DESIGN.md` anteriores donde los contradiga, salvo lo que matizan los puntos siguientes. Lo que el brief no cubre se decide con sus principios (§3) y, si afecta a lo que ven las usuarias, se pregunta.
  2. **Nivel** (revierte D-045 en la quedada). En la quedada es **obligatorio**: principiante / medio / avanzado / todos. En el perfil es **opcional**: empezando / 5–10 km / media o más / trail. Migración: `BEGINNER` → principiante / empezando, `INTERMEDIATE` → medio / 5–10 km, `ADVANCED` y `EXPERT` → avanzado / media o más. Trail no tiene equivalente y queda vacío. T52 queda obsoleta.
  3. **El enlace de una quedada pública vale como invitación** para registrarse (T25 sigue en `INVITE_ONLY`). Los enlaces de quedadas privadas, no.
  4. **Sin sesión** (ficha pública y vista previa de WhatsApp): solo el número («6 de 12 van»), **sin caras ni nombres**. Las caras, solo con sesión. En las quedadas personales, la vista previa **nunca** muestra el punto exacto (S-2). **D-023 prevalece sobre UX-1/UX-4 para quien no tiene sesión.**
  5. **Grupos de chat de usuarias**: se quedan dentro de «Privados» como conversación de grupo, sin inversión nueva. Se revisan si las métricas muestran que no se usan.
  6. **Chat general de comunidad**: se **archiva en solo lectura** (no se migra ni se borra).
  7. **Avisos del Muro**: solo los publican las **capitanas** (propietaria y moderadoras), firmados por la comunidad (D-032). Las miembros aparecen en el Muro a través de los álbumes y los recuerdos de quedada.
  8. **Quedadas futuras sin coordenadas o con «Por definir»** pasan a borrador y se avisa a la organizadora. Las pasadas no se tocan.
  9. **Medición** (eventos del brief §9): **tabla propia en el backend, sin terceros**. Se actualiza la política de privacidad.
  10. **Barra inferior en la Fase 1** (paso intermedio hasta Explorar): **Inicio · Quedadas · + Crear · Comunidades · Perfil**, con **texto bajo cada icono** (UX-19) y la búsqueda en la barra superior.
  11. **Duración:** una quedada pasa a «celebrada» en inicio + duración estimada, o a las **3 h** si no la tiene; ahí se preguntará «¿Fuiste?». Las 12 h de D-038 se mantienen para lo que ya cubren (seguir visible «En curso», vida del chat). **Nota (Yago, 2026-12-17, BUG-194):** ya no: las 3 h valen también para «En curso» y los listados (`EventSchedule.DEFAULT_DURATION`); las 12 h quedan solo para la vida del chat.
  12. **Zona de la usuaria** (V-1): la **ciudad del perfil**, y un botón «Usar mi ubicación» que pide el GPS **solo al pulsarlo**, para no obligarla a buscar su ciudad. Solo se guarda **el centro de la ciudad** (geocodificación inversa), nunca su posición real (E-8, S-4).
  13. **Métrica V-6**: **marca manual** «Duplica una quedada» que pone la administración desde el panel; el panel las cuenta por semana.
  14. **V-3** (aviso a las miembros cuando su comunidad publica una quedada) **entra en la Fase 1**, con su interruptor en Ajustes.
  15. **Ilustraciones de los estados vacíos**: SVG sencillos hechos por Claude a partir del logo y con los tokens. Podrá sustituirlos más adelante una diseñadora externa.
  16. **Fusión de Vigo:** se conserva «Vigo y alrededores ESP» (más miembros y contenido) y se renombra a **«Asaltamontes Vigo»**, con el patrón de Asaltamontes Madeira. La herramienta (T66) la ejecuta **Yago** en producción.
  17. **Punto exacto:** se confirma la regla del brief §4. Quedada de comunidad verificada: exacto para todas. Quedada personal: zona aproximada hasta apuntarse, salvo que la organizadora lo haga público.
  18. **Orden de la Fase 1:** primero lo que valida el ciclo: validación al publicar (Q-4), tarjeta única, franja de próximas en Inicio y enlace público con vista previa. Los refactors grandes, después.
- **Interpretaciones de Claude** (se confirman en la PR de cada tarea):
  - **UX-8 y UX-12 frente a «Éxito: sin aviso» de `DESIGN.md`:** no hay pop-ups. La confirmación de «Voy» la dice el propio botón con una animación breve («¡Te esperamos el domingo!», respetando `prefers-reduced-motion`). Al publicar, se entra en la quedada creada, que la primera vez muestra arriba la tarjeta final y «Compartir por WhatsApp».
  - **«Privada»** es una visibilidad (`PRIVATE`: solo por enlace o invitación), no un tipo: la visibilidad ya es un eje propio en el modelo (`PUBLIC`/`COMMUNITY`).
  - **«Puede que sí»** no ocupa plaza ni entra en el chat de la quedada.
- **Consecuencias:** modifica D-037 (D-051), D-045 (punto 2), D-047.2 (Explorar en la Fase 2), D-038.2 (punto 11), D-032 (punto 7), D-024 (punto 12) y las reglas de `DESIGN.md` que se marcan allí. El plan está en `ROADMAP.md` («Fase Q1») y en las fichas T57–T70.

## D-053 · Revisión de Yago de la propuesta visual de Q1 (2026-11-30)
- **Matizada por D-069 (2026-12-02):** la tarjeta «Primeros pasos» (solo usuarias nuevas, se puede cerrar) es la excepción; desde el 2026-12-08 va en su perfil, no en Inicio, así que Inicio sigue sin estados vacíos. El resto del punto 2 sigue en pie.
- **Contexto:** comentarios de Yago a la PR de T58a (maquetas de la Fase Q1).
- **Decisión (Yago):**
  1. **Barra inferior solo con iconos**, sin texto debajo: los iconos se entienden. **No se aplica UX-19** y se corrige D-052.10 en ese punto; el orden de la barra sigue igual.
  2. **Estados vacíos con texto corto y pequeño**, sin ilustraciones, y solo donde hace falta (comunidad, quedadas, perfil). **En Inicio, ninguno**: es intrusivo. Sustituye a D-052.15 y matiza UX-10 e I-3.
  3. **Nada de ilustraciones inventadas**: para lo que pida una imagen (retos, logros), **emojis**. En «aún no tienes comunidades o quedadas», ni eso. Los iconos de la interfaz (chips de terreno, barras de nivel) se quedan (Yago lo aclaró en la PR).
  4. **Sin botón «Guardar borrador».** *Propuesta de Claude, a confirmar:* el borrador se guarda solo al salir del formulario con algo escrito.
  5. **Ficha de comunidad sin pestañas ni filtros**: las próximas quedadas y el muro en una sola lista, y las miembros tocando su número en la cabecera. Sustituye a C-2 («Quedadas · Muro · Miembros»).
  6. **El icono de Mensajes de la cabecera lleva un punto, no el número** de no leídos, igual que Notificaciones: más simple y limpio. El número sigue en el `aria-label`; el globo del icono de la app (D-046.4) no cambia.
  7. Se sigue diciendo **«miembros»**, como en el resto de la app.
- **Consecuencias:** `DESIGN.md` §2 bis y «Contadores de la cabecera»; fichas T57c, T59b, T63 (incluye el punto de Mensajes), T64, T65 y T70.

## D-054 · Quién puede crear quedadas de una comunidad (2026-11-30)
- **Modificada por D-060 (2026-12-02):** firmar como la comunidad es solo de las capitanas de una comunidad **oficial** («Oficial Asaltamontes»); el aviso V-3 salta con las quedadas de cualquier capitana.
- **Contexto:** al implementar T57a. Hasta ahora solo la propietaria y las moderadoras podían crear quedadas de una comunidad; el brief (§4) pide que baste con ser miembro para crearla «en nombre de la comunidad».
- **Decisión (Yago):** cualquier **miembro activa** (no silenciada ni expulsada) puede crear una quedada **suya dentro de la comunidad** («Quedada de Lucía»). **Firmarla como la comunidad** («Quedada de Asaltamontes Vigo ✓», `hostedByCommunity`) es solo de la propietaria y las moderadoras (las capitanas).
- **Consecuencias:** T57a (V46). Las quedadas de comunidad anteriores quedan firmadas por la comunidad. La moderación de la comunidad sigue pudiendo editar y cancelar cualquier quedada de la comunidad (D-026).

## D-055 · La zona de la usuaria es una sola y es privada (2026-12-01)
- **Contexto:** revisión de Yago de #398 (T59a). La primera versión guardaba la zona aparte de la ciudad del perfil, que era pública.
- **Decisión (Yago):** hay **un solo valor**, la ciudad del perfil, con su centro redondeado a ~1 km. Es **privada**: no se muestra a nadie, tampoco en su propio perfil, y no hay opción para enseñarla. Solo se usa por dentro para recomendar quedadas, usuarias y comunidades. Si una usuaria quiere decir de dónde es, lo escribe en su biografía.
- **Consecuencias:** V48 añade solo `home_lat` y `home_lng`, ligados a `user_profiles.city`. El perfil público devuelve `city` vacío. Escribir la ciudad a mano en Editar perfil borra el centro hasta que la app vuelva a mandar la zona. La política de privacidad lo explica (versión 2026-12-01). Matiza D-052.12.

## D-056 · El punto de encuentro es exacto; la protección es quién puede ver la quedada (2026-12-01)
- **Contexto:** al preparar T61 (zona aproximada hasta apuntarse, brief §4, A-3, S-2). Yago señala que ocultar el punto no protege: cualquiera con cuenta se apunta, ve el punto exacto y se desapunta. Solo da una falsa sensación de seguridad a la organizadora y molesta a quien va de buena fe.
- **Decisión (Yago):**
  1. **No hay zona aproximada.** Quien puede ver una quedada ve su punto exacto. Se descarta `point_visibility` y el desplazamiento del centro.
  2. **La protección está en quién puede verla:** una quedada dentro de una comunidad puede ser «Solo miembros de la comunidad» (ya existe; en una comunidad privada, entrar exige que la acepten las capitanas). El formulario dice claramente que una quedada pública la ve cualquiera con cuenta, punto incluido, y cómo limitarla.
  3. **Sin sesión nunca se ve el punto exacto** (enlace público y vista previa de T60): solo la ciudad. Tener cuenta (hoy con invitación, T25) es el filtro mínimo. Sustituye a S-2.
  4. **«Con aprobación»** (la organizadora acepta a cada persona y solo las aceptadas ven el punto) es la única variante que protegería en quedadas abiertas. Se queda para Q2 si la beta lo pide.
- **Consecuencias:** T61 se reescribe («El punto exacto y quién lo ve», pequeña, sin migración ni security-reviewer). T60a ya no depende de T61 para el punto: aplica el punto 3. T62b y T64a ya no esperan a T61 por la zona. Sustituye a la regla del brief §4 «Punto exacto» y a A-3 y S-2 en lo que choquen. Responde la pregunta abierta del brief §10 sobre esa regla.


## D-057 · Quedada personal «Solo mis seguidoras» y elegir quién la organiza (2026-12-02)
- **Punto 1 sustituido por D-059 (2026-12-02):** la quedada personal restringida es «Solo amigas» (seguimiento mutuo), no «seguidoras», y sus interpretaciones sobre «seguidoras» quedan sin efecto. El punto 2 sigue en pie.
- **Contexto:** comentarios de Yago en la PR de la T61 nueva (#409), tras D-056.
- **Decisión (Yago):**
  1. Una quedada **personal** (fuera de una comunidad) puede ser **privada**: solo la ven **sus seguidoras**. Es la tercera visibilidad (`FOLLOWERS`), junto a `PUBLIC` y `COMMUNITY`, y se aplica en todas las salidas como las otras (D-056: quien la ve, ve el punto exacto).
  2. En el formulario de crear quedada tiene que ser **fácil elegir quién la organiza**: la comunidad (firmada por ella, solo capitanas, D-054), ella dentro de una comunidad, o ella por su cuenta.
- **Interpretaciones de Claude** (se confirman en la PR de cada tarea):
  - «Seguidoras» son las que la siguen con el seguimiento aceptado (en un perfil privado, solo las aprobadas). Las solicitudes pendientes no cuentan.
  - Quien ya está apuntada la sigue viendo aunque deje de seguirla (no se la echa de la quedada). La organizadora siempre la ve.
  - Como las de comunidad «Solo miembros», no tiene enlace público ni vista previa (T60), y su enlace no vale como invitación (D-052.3).
  - El aviso de nueva quedada (V-3) es de comunidad; una quedada `FOLLOWERS` no avisa a nadie por ahora.
- **Consecuencias:** T72 (backend + formulario, `security-reviewer`, migración del `CHECK` de visibilidad) y T73 (selector «Quién la organiza»). Los textos de T61 (`whoSeesThePoint`) ganan el caso «Solo tus seguidoras». T64a usa el selector de T73.

## D-058 · Guía de producto del 2026-12-02: referencia complementaria, dónde se documenta y decisiones de partida (2026-12-02)
- **Modificada por D-080 (2026-12-10):** el despliegue completo tiene fecha: lanzamiento cerrado hacia el 21 de febrero de 2027 y apertura pública el 8 de marzo. La puerta B es una métrica de seguimiento, no una condición.
- **Orden (punto 5) concretado por D-074 (2026-12-02):** orden unificado en `ROADMAP.md` y T74 dividida en T74a/T74b.
- **Contexto:** Yago entrega una guía ([`GUIA-2026-12-02-producto.md`](GUIA-2026-12-02-producto.md)) con posicionamiento, principios de publicidad, métricas, propuestas P1–P14 / M1–M7 y fases A–C. Auditoría frente al código en [`AUDITORIA.md`](AUDITORIA.md).
- **Decisión (Yago):**
  1. La guía **completa** el brief del 30-11 (D-052), no lo sustituye. Donde chocaba con decisiones vigentes se ha corregido (D-056, D-057/D-059, D-068).
  2. **Tracker (G1, G2):** las «issues» son fichas `docs/ai/tasks/Txx`; fase, área y prioridad van como campos de cada ficha. Sin GitHub Issues.
  3. **Documentación (G3):** en `docs/ai/`. `VISION.md` y `PRINCIPIOS.md` no se crean porque repetirían el brief §3: lo nuevo (posicionamiento, publicidad, alcance) vive en la guía y el brief la enlaza. Sí se crean `METRICAS.md` y `AUDITORIA.md`. Las decisiones siguen en este archivo.
  4. **Despliegue completo (G4):** ligado a la puerta de la Fase B (≥ 50 % de activación a 7 días), con **revisión obligatoria el 2027-03-31** si no se ha alcanzado.
  5. **Orden:** primero se cierra lo que está en vuelo de Q1 (PRs abiertas, T72, T73, T60, T62b); después P2 y P13, y el resto de Q1 (T64–T70) intercalado con la Fase A. **Máximo 2–3 PRs abiertas** antes de abrir otra.
  6. **Decisiones de partida T1–T9** (la guía §7): coordinadoras designadas por la dirección con criterios públicos y retirables; sin pagos a organizadoras ni coordinadoras por métricas (una comisión por patrocinio local, aplazada y fuera de la app); comunidades abiertas con barrera suave, aviso de duplicado por zona y archivado de inactivas; zona obligatoria y tema opcional, los temas como etiquetas; un único distintivo «Oficial Asaltamontes»; tres tipos de quedada (Oficial, De miembro, Personal); la recomendación filtra por relevancia y desempata por confianza; lo patrocinado no usa la personalización; empezar con reglas restrictivas y abrirlas con datos.
- **Consecuencias:** `ROADMAP.md` gana «Fases A–C» y las fichas T74–T93; el brief enlaza la guía.

## D-059 · La quedada personal es «Solo amigas»: seguimiento mutuo (2026-12-02)
- **Contexto:** D-057.1 definió `FOLLOWERS` («solo mis seguidoras»). Pero seguir a un perfil público no requiere aprobación (`FollowService.followUser`): solo los perfiles privados aprueban solicitudes (`FollowRequest`). Con perfil público, cualquiera vería la quedada con solo seguirla.
- **Decisión (Yago):** la quedada personal restringida la ven **la organizadora y las personas con las que se siguen mutuamente** («Solo amigas»). Seguir de vuelta hace de aprobación, sin modelo nuevo, con perfil público o privado. Quien ya está apuntada la sigue viendo (D-057). Sin enlace público, vista previa ni invitación (D-057). **Candidata para Q2:** «Con aprobación» por quedada (D-056.4).
- **Consecuencias:** modifica D-057.1 y sus interpretaciones sobre «seguidoras». T72 se reajusta (valor de la enumeración y texto del selector «Solo amigas»).

## D-060 · «Oficial Asaltamontes» = comunidad verificada; solo las oficiales firman quedadas (2026-12-02)
- **Sustituida por D-077 (2026-12-04)** salvo el punto 6 (renombrar desde la administración no quita el sello), que sigue.
- **Contexto:** la guía pide un único distintivo (T5). La verificación de T33 ya la concede y retira la administración. Hoy cualquier comunidad, verificada o no, puede firmar «Quedada de X ✓» (`hosted_by_community`, D-054), y V46 marcó como firmadas todas las quedadas de comunidad anteriores. Según Yago, hoy **no hay ninguna comunidad verificada** y hay pocas en total: el impacto en datos es mínimo (lo confirmará con una consulta).
- **Decisión (Yago):**
  1. La verificación pasa a llamarse **«Oficial Asaltamontes»** en toda la interfaz; un solo distintivo.
  2. **Solo las capitanas de una comunidad oficial** firman quedadas como la comunidad. En las demás, la quedada de una capitana es «Quedada de [nombre]» dentro de la comunidad.
  3. Migración: las quedadas **futuras** firmadas en comunidades no oficiales pasan a no firmadas, con aviso a su organizadora. Las pasadas no se tocan. Nada se borra.
  4. Si una comunidad pierde el sello, sus quedadas firmadas siguen visibles **sin ✓ ni «Oficial»**.
  5. **V-3** (aviso a las miembros) salta con las quedadas publicadas por una **capitana en cualquier comunidad**, oficial o no.
  6. **Renombrar desde la administración no quita el sello** (sí lo sigue quitando el renombrado por la propietaria o el cambio de propietaria). Necesario para la fusión de Vigo (D-052.16).
- **Consecuencias:** modifica D-054 (firmar = capitanas **de comunidad oficial**) y T59d (V-3). Tarea T75.

## D-061 · Coordinadoras = capitanas de comunidades oficiales; regla de propietaria y cuenta de la asociación (2026-12-02)
- **Contexto:** P11 y T1 piden una coordinadora designada por la dirección. El código ya tiene OWNER/MODERATOR con los permisos de moderación (D-026, `isCommunityStaff`), pero la propietaria nombra a las moderadoras sin pasar por la administración, y la administración no puede cambiar roles dentro de una comunidad. No hay ninguna «cuenta de la asociación»; la `STAFF` (D-041) no sirve: solo panel e invisible.
- **Decisión (Yago):**
  1. **Coordinadora** = OWNER o MODERATOR de una comunidad oficial. No se crea un rol nuevo.
  2. El panel permite a la administración **ascender o retirar** capitanas en comunidades oficiales; queda en `admin_audit_log`. La propietaria puede seguir nombrando moderadoras, y queda en el registro de moderación que ve el panel. Pasa por `security-reviewer`.
  3. **Regla:** una comunidad oficial tiene como OWNER a la **cuenta de la asociación** o a una **coordinadora designada por la dirección**.
  4. **Cuenta de la asociación:** `@asaltamontesfemale`, cuenta normal (`PERSON`) sin rol de administración, creada con «Continuar con Google» desde una cuenta de Google de la asociación **con verificación en dos pasos** (el segundo factor lo pone Google; no hay TOTP en la app). La gestiona la dirección. Perfil: nombre «Asaltamontes Female», logo, biografía «Cuenta oficial del club Asaltamontes Female (Vigo). Asociación sin ánimo de lucro. Quedadas oficiales y avisos del club» y enlace a la web del club.
  5. Criterios de designación y compromiso de la coordinadora: texto visible en la app (enlace desde la ficha de la comunidad oficial). El texto lo redacta la dirección.
- **Consecuencias:** T76 (panel y regla), T74 (puesta en marcha). Pendiente: Yago confirmará con una consulta las propietarias actuales.

## D-062 · Límite de quedadas abiertas por usuaria (2026-12-02)
- **Decisión (Yago):** cualquiera con cuenta sigue pudiendo crear quedadas (D5). Máximo **3 quedadas futuras publicadas a la vez** por usuaria (en la configuración). No cuentan los borradores ni las firmadas por una comunidad oficial; las capitanas de comunidades oficiales quedan exentas. Sin aprobación previa: moderación posterior (capitanas y denuncias).
- **Consecuencias:** T78.

## D-063 · Confirmación de asistencia (2026-12-02)
- **Decisión (Yago):**
  1. Al pasar a «celebrada» (inicio + duración, o 3 h, D-052.11), las apuntadas con «Voy» reciben **«¿Fuiste?»** (Sí / No).
  2. La organizadora (o las capitanas, si está firmada por la comunidad) puede marcar o corregir **durante 7 días**; si contradice a la usuaria, **prevalece la organizadora**.
  3. Quien no contesta queda **«sin confirmar»**, que **no es** «no asistió».
  4. En la métrica principal y en los informes a marcas **solo cuentan las asistencias confirmadas**.
- **Consecuencias:** T79; `METRICAS.md`.

## D-064 · Comunidades: requisito para crear, zonas y archivado (2026-12-02)
- **Decisión (Yago):**
  1. **Requisito (D15):** 4 semanas de cuenta. Cuando exista la confirmación de asistencia (T79), además **2 asistencias confirmadas**. Valores en la configuración. Exentas la administración y la cuenta de la asociación.
  2. **Zona (D16):** lista de zonas que define la administración (nombre, centro, radio), empezando por **Vigo** y **Madeira**. Toda comunidad elige una (obligatoria); si la suya no está, la pide desde un formulario. Migración de las existentes: si la ciudad o el nombre contienen Vigo o un municipio del área (Baiona, Nigrán, Redondela, Cangas, Moaña, Gondomar, Mos, O Porriño), pasan a Vigo; si contienen Madeira o Funchal, pasan a Madeira; el resto queda sin zona y fuera del descubrimiento hasta tenerla, y se lista en la PR para que decida Yago.
  3. **Aviso de duplicado:** al crear, si ya hay una comunidad (sobre todo oficial) en esa zona, se ofrece unirse a ella.
  4. **Inactividad (D17):** sin quedadas publicadas en **60 días**, fuera de recomendaciones y descubrimiento (sigue en la búsqueda y por enlace). A los **6 meses** sin quedadas ni publicaciones, aviso a la propietaria; **30 días después**, archivada (solo lectura, fuera de la búsqueda, la propietaria puede reactivarla). **Las oficiales nunca se archivan solas.** Plazos en la configuración.
- **Consecuencias:** T82, T83. Sustituye a la zona «centro + radio» que dibuja la creadora (brief C-5) en la Fase Q2.
- **Modificada por D-081 (2026-12-11):** los puntos 2 y 3. La comunidad elige su municipio y la zona se asigna sola; desaparece «Mi zona no está».

## D-065 · Quedadas recurrentes y recordatorios (2026-12-02)
- **Decisión (Yago):**
  1. Series **semanales y quincenales**. Se generan las próximas **4 ocurrencias** como quedadas normales enlazadas; una tarea diaria mantiene 4 por delante.
  2. Apuntarse a la serie apunta a todas las futuras; se puede salir de una suelta. Editar o cancelar una ocurrencia no toca las demás; editar la serie cambia solo las futuras.
  3. Recordatorios de 24 h y 2 h como ahora, con un interruptor «Recordatorios de quedadas» en Ajustes.
  4. **Contra apuntadas fantasma:** (a) el recordatorio de 24 h lleva un botón directo **«Esta semana no puedo»** (cancela esa ocurrencia, no la serie); (b) con **3 ocurrencias seguidas sin confirmar asistencia**, se le pregunta si sigue en la serie y, si no responde, sale de las futuras **sin penalización**. Valores en la configuración.
- **Interpretación de Claude (a confirmar en la PR):** los botones de acción de una notificación no existen en Safari de iPhone; ahí el toque abre la ocurrencia con «Esta semana no puedo» destacado. La regla (b) necesita T79.
- **Consecuencias:** T80.

## D-066 · Recomendación puntuada de quedadas y etiquetas (2026-12-02)
- **Decisión (Yago):**
  1. **Filtro duro:** fecha dentro de la ventana, en su zona o en sus comunidades (o de sus amigas, D-059), con plazas o lista de espera.
  2. **Relevancia:** cercanía en fecha, distancia, nivel y ritmo compatibles. **Sin ritmo = todos los ritmos; nivel `ALL` = todos los niveles.**
  3. **Confianza** (multiplicador): oficial ×1,5; de miembro de una comunidad oficial ×1,2; resto ×1.
  4. **1 de cada 5 huecos** reservados a quedadas de miembros cuya organizadora tenga ≥ 2 quedadas pasadas con asistentes confirmadas. Es un mínimo, no un techo: fuera de esos huecos compiten con su puntuación normal.
  5. Pesos en la configuración (no en el panel mientras no haga falta).
  6. **Etiquetas:** lista cerrada que amplía la administración. Iniciales: principiantes, intervalos, cuestas, largas, trail técnico, asfalto, con café, de noche, con carrito, fin de semana. Terreno y nivel son campos, no etiquetas.
  7. Lo patrocinado queda fuera (T8).
- **Consecuencias:** T84, T85.

## D-067 · Anfitriona y ficha sin sesión (2026-12-02)
- **Decisión (Yago):**
  1. **Anfitriona** elegida por la organizadora entre las apuntadas (puede ser ella misma). Aviso «X viene por primera vez» a la organizadora y a la anfitriona.
  2. **Sin sesión** se ve: título, tipo, fecha con año, **solo la ciudad**, distancia, nivel, ritmo, terreno, «Nadie se queda atrás», «6 de 12 van» y quién organiza **solo si es una comunidad oficial**. Nunca nombres, caras ni punto exacto (D-052.4, D-056.3).
- **Consecuencias:** T87 y T60.

## D-068 · Ritmo opcional con empujón; plazas vacías = sin límite (2026-12-02)
- **Contexto:** la guía (P13) pedía ritmo y plazas obligatorios; el brief no.
- **Decisión (Yago):** se mantiene el brief: **ritmo opcional** y **plazas vacías = sin límite**. Para animar a rellenar el ritmo, sin bloquear: en el paso «Cómo» del formulario guiado, chips de ritmo sugeridos según el nivel (p. ej. principiante → 7:00–8:00) y un chip «Sin ritmo fijo»; relleno con el ritmo de su última quedada; la vista previa muestra «Ritmo: todos» si queda vacío; sin avisos al publicar (D-053), solo una pista en el campo («Ayuda a que sepan si encajan»). En la recomendación, sin ritmo = todos los ritmos.
- **Consecuencias:** T64a.

## D-069 · Primeros pasos y estados vacíos que enseñan; puesta en marcha (2026-12-02)
- **Contexto:** las usuarias aún no saben bien cómo usar la app y el uso es bajo.
- **Decisión (Yago):**
  1. Se mantiene D-053 (texto corto, sin ilustraciones ni ventanas emergentes), salvo esto: en Inicio, una **tarjeta «Primeros pasos»** solo para usuarias nuevas, que se puede cerrar, con 3 pasos enlazados (pon tu zona · únete a tu comunidad · apúntate a una quedada) que se marcan solos; desaparece al completarlos o al cerrarla. Matiza D-053.2.
  2. Se repasa cada estado vacío para que diga qué hacer («Aún no hay quedadas esta semana en Vigo. Crea la primera», «Únete a Asaltamontes Vigo»).
  3. **Puesta en marcha inicial:** cuenta de la asociación, comunidades oficiales de Vigo y Madeira verificadas, coordinadoras asignadas y una primera quedada oficial semanal en Vigo. Si las series (T80) no están a tiempo, se crean a mano 4 ocurrencias con «Duplicar».
- **Matiz (Yago, 2026-12-08, PR 433):** la tarjeta «Primeros pasos» va en **su perfil**, no en Inicio.
- **Consecuencias:** T86, T74.

## D-070 · El distintivo oficial también para la cuenta de la asociación (2026-12-02)
- **Decisión (Yago):** el mismo distintivo «Oficial Asaltamontes» puede marcar una **cuenta**, solo desde el panel de administración. Por ahora solo `@asaltamontesfemale`. Las coordinadoras no lo llevan: las identifica su comunidad oficial.
- **Consecuencias:** T77.

## D-071 · Propuestas de prioridad media: valores por defecto (2026-12-02)
- **Contexto:** Yago pidió agrupar D7–D9 con las recomendaciones de Claude como respuesta por defecto (las puede cambiar en la revisión). D10–D13 se revisaron una a una: D-072 y D-073.
- **Decisión (recomendación de Claude, aprobada por Yago el 2026-12-02):**
  1. **Rachas (D7):** «X de las últimas N semanas» (p. ej. 4 de 6). Las ve solo ella; lo público es el logro, si decide publicarlo. Nunca se reinicia a cero por una semana perdida.
  2. **Resumen semanal (D8):** push semanal; email solo si lo activa. **Tope global:** como máximo 3 push al día que no sean de chat ni recordatorios de quedadas a las que va (resumen, V-3, «me gusta», etc.); lo que sobra se queda en la bandeja de notificaciones.
  3. **Recuperación humana (D9):** «habitual» = ≥ 3 asistencias confirmadas en las últimas 8 semanas; tras **3 semanas** sin asistir, aviso solo a la organizadora de la serie o capitana de la comunidad; como mucho un aviso por persona y organizadora cada 60 días. La app solo sugiere.
- **Consecuencias:** propuestas posteriores al despliegue completo; sin fichas todavía.

## D-072 · Perfil: seguidoras privadas y quedadas asistidas solo para amigas (2026-12-02)
- **Modificada por D-079 (2026-12-10):** el punto 1 se revierte (seguidoras y siguiendo vuelven a ser públicos). Los puntos 2 y 3 siguen en pie, pero las asistidas no van con los contadores de la cabecera: tienen su sección en el perfil desplazable (T97).
- **Contexto:** pregunta D10 de la guía (P10, brief P-2). Hoy los contadores de seguidoras y siguiendo, y sus listas, se ven en todo perfil público (`Profile.jsx`). La pestaña de quedadas del perfil solo muestra las que organiza, nunca a cuáles va (`UserEventsController`, D-023).
- **Decisión (Yago):**
  1. **Contadores y listas de seguidoras y siguiendo: solo los ve ella.**
  2. **En público:** el **número** de quedadas asistidas (confirmadas, D-063), los **logros que ella publique** y **sus comunidades**.
  3. **La lista de quedadas asistidas** (cuáles, cuándo, dónde) **solo la ven sus amigas** (seguimiento mutuo, D-059) y ella.
- **Motivo de seguridad:** la lista de quedadas a las que ha ido revela **rutinas de lugar y horario** («los martes a las 19:00 en Samil»). Con un perfil público y seguir sin aprobación, cualquiera podría saber dónde encontrarla. Por eso solo el número es público, y el detalle se limita a personas a las que ella sigue de vuelta. Es coherente con D-056 (la protección es quién ve) y con «Nunca mostramos dónde estás» (S-4).
- **Consecuencias:** T90 (perfil y DTO público); la lista de asistidas aparece cuando exista T79. Sustituye a brief P-2 en lo que choque (allí las seguidoras pasaban «a segundo plano»; ahora son privadas).

## D-073 · Marcas: quién gestiona, códigos y umbral de los informes (2026-12-02)
- **Contexto:** preguntas D11–D13 de la guía (M1, M3, M4).
- **Decisión (Yago):**
  1. **D11:** el contenido de marca lo gestiona **solo la administración**, al principio.
  2. **D12:** **código genérico por campaña.** En el informe la cifra se llama **«Veces que se vio el código»**, nunca «canjes», porque no mide canjes reales. Códigos únicos por usuaria solo si una marca lo exige.
  3. **D13:** umbral mínimo **5**; por debajo se muestra **«< 5»**. Los informes **agregan por campaña o por mes**, nunca por quedada suelta, para superar el umbral con el volumen actual.
- **Consecuencias:** T91 (panel solo de administración), T93 (umbral, agregación, nombre de la cifra), M3 después del despliegue. Matiza la guía §5 («canjes») y `METRICAS.md`.

## D-074 · Revisión de coherencia del backlog tras la guía (2026-12-02)
- **Modificada por D-080 (2026-12-10):** la puerta A ya no condiciona nada (punto 5) y React Native se decide después del 8M (punto 6).
- **Contexto:** revisión de todas las fichas pendientes o en curso frente a T74–T93 y D-058 a D-073 (PR #412). Yago aprobó los cambios uno a uno.
- **Decisión (Yago):**
  1. **Fichas al día:** T54 y T24 hechas; T07 sustituida por T07c; T29 y T38 cerradas (absorbidas por T58a/T70 y T65b); T32 cerrada y **T32d descartada** (ordenar Explorar por «me gusta» es un feed algorítmico, guía §3).
  2. **Sin visibilidad `PRIVATE`** («solo por enlace»): las visibilidades de quedada son `PUBLIC`, `COMMUNITY` y `FRIENDS`. Nunca se implementó (V5 solo admite `PUBLIC`/`COMMUNITY`): 0 quedadas que migrar. Si hubiera existido, habría pasado a `FRIENDS`.
  3. **Filtros de quedadas en la búsqueda** (barra superior), no en la pestaña Quedadas: **D-047.2 sigue en pie** hasta Explorar (Q2).
  4. **Fusiones y alcances:** T81 en T69c (una pantalla «Métricas»; sin T79, «Apuntadas (sin confirmar)», nunca como métrica principal); T70b en T86; la parte de Inicio de T90 en T59c (T90 queda en el perfil); T65a con «Oficial», zona, criterios y cifras; T64a sin recurrencia y con sitio para T84, T87 y T78; T66 renombra desde la administración sin quitar el sello; T34 pasa a la Fase C como requisito de T91.
  5. **T74 se divide:** **T74a ya** (cuenta de la asociación y quedada semanal fija en Vigo, a mano si hace falta; la asistencia se apunta fuera de la app hasta T79) y **T74b** (sello, coordinadoras, fusión) donde estaba T74. **La puerta A cuenta oficialmente desde que T79 está en producción**; el hábito empieza ya.
  6. **React Native (D-051):** se decide al cumplir la puerta A.
  7. **Política de privacidad:** cada tarea que cambie datos personales redacta su parte del texto en su PR, pero **`TERMS_VERSION` se sube una sola vez por despliegue** que incluya cambios de datos, no en cada tarea, para no pedir aceptar los términos cada semana. Como cada merge a `main` despliega (CLAUDE.md), en la práctica **Yago decide en qué PR se sube**, agrupando los textos de varias PRs ya mergeadas; hasta entonces el texto nuevo puede estar publicado sin pedir aceptación (la política informa, no pide consentimiento).
- **Consecuencias:** `ROADMAP.md` con el orden unificado; fichas citadas. Matiza D-051, D-058.5 y la práctica de T59a (que subió la versión en su PR).

## D-075 · Quién ve las quedadas es un ajuste, no una elección de cada quedada (2026-12-02)
- **Contexto:** comentarios de Yago en #416 (T73), después de T72 («Solo amigas») y T61.
- **Decisión (Yago):**
  1. **Quién ve las quedadas** se configura en la **comunidad** (sus quedadas: «Todas» o «Solo miembros») o en la **usuaria** (sus quedadas personales: «Todas» o «Solo amigas»), no en el formulario de crear o editar quedada. El formulario solo dice quién la verá y dónde se cambia.
  2. **Al cambiar el ajuste, cambian también las quedadas futuras ya creadas** (publicadas y borradores; las pasadas y canceladas, no).
- **Interpretaciones de Claude** (se confirman en la PR):
  - En la comunidad solo lo cambia la **propietaria**, como la visibilidad de la comunidad.
  - **Quien ya está apuntada a una quedada la sigue viendo** aunque el ajuste la cierre (también en «Solo miembros», no solo en «Solo amigas»).
  - Por compatibilidad con apps con el formulario antiguo en caché, la API sigue aceptando `visibility` al crear, pero **solo puede restringir**: «PUBLIC» toma el ajuste. Al editar, `visibility` se ignora.
  3. **(Yago, #417)** Las quedadas personales tienen tres opciones: **Todas**, **Mis seguidoras** (seguimiento aceptado; las solicitudes pendientes no cuentan) y **Mis amigas** (seguimiento mutuo, D-059). Con un perfil público, cualquiera puede seguir sin aprobación, así que «Mis seguidoras» protege menos que «Mis amigas».
  4. **(Yago, #417)** En los formularios, textos mínimos: la línea de quién la verá se queda en «La ven: … · Cambiar»; la explicación vive donde se cambia el ajuste.
- **Consecuencias:** T94. Sustituye a la elección de visibilidad en el formulario de T61/T72/T73 y a la edición PUBLIC↔FRIENDS de T72.

## D-076 · Una quedada puede tener su propia visibilidad, y el ajuste no la pisa (2026-12-03)
- **Contexto:** hallazgo del `security-reviewer` en #417 (un cambio de ajuste abría quedadas restringidas a mano) y comentario de Yago al mergearla.
- **Decisión (Yago):** el ajuste de la comunidad o de la usuaria (D-075) es **el valor por defecto**. Una quedada puede tener **una visibilidad elegida a propósito** (más abierta o más cerrada: «una usuaria puede querer hacer una quedada pública una vez»). Esa visibilidad **no la pisa** un cambio posterior del ajuste.
- **Interpretaciones de Claude** (se confirman en la PR):
  - En el formulario, «La ven: … · Cambiar» abre la elección para esa quedada, con un enlace al ajuste para todas. Al editar también se puede elegir.
  - En una comunidad con «Solo miembros», **abrir una quedada a todas solo pueden las capitanas**, salvo que la comunidad lo permita a cualquier miembro (**ajuste de la comunidad, Yago en #418**: «Quién puede abrir una quedada a todas», por defecto «Solo las capitanas», lo cambia la propietaria). Restringir puede cualquiera.
  - `PATCH visibility: null` vuelve a seguir el ajuste.
  - Las quedadas ya existentes cuya visibilidad no coincide con el ajuste actual se marcan como elegidas (antes de T94 cada quedada elegía la suya).
- **Consecuencias:** T95. Matiza D-075.1 y D-075.2.

## D-077 · El ✓ de la comunidad basta: sin «Oficial Asaltamontes» ni firma restringida (2026-12-04)
- **Contexto:** Yago, al revisar #421 (T75 según D-060).
- **Decisión (Yago):** el ✓ junto al nombre de la comunidad ya dice que está verificada, y con él, sus quedadas («Quedada de Trail Vigo ✓» o «… en Trail Vigo»). No hace falta el rótulo «Oficial Asaltamontes» ni restringir quién firma.
  1. El sello sigue llamándose **«Verificada»** y se muestra con el ✓, como hasta ahora. Cualquier capitana firma como la comunidad (D-054); el ✓ sale solo si la comunidad está verificada.
  2. No hay migración: nada se desfirma.
  3. Sigue de D-060: **renombrar desde la administración no quita el sello** (para la fusión de Vigo).
  4. Sigue de D-060: el aviso a las miembros (V-3) salta cuando **cualquier capitana** publica en la comunidad, firmada o no. El texto dice quién: la comunidad si va firmada, ella si es suya.
- **Icono (Yago, 2026-12-11):** sello festoneado con check (`MdVerified`), el mismo en cuentas y comunidades.
- **Consecuencias:** T75 se reduce a lo anterior. T77 (distintivo de cuenta) y T76 (coordinadoras), que partían de D-060, se revisan antes de empezarlas.

## D-078 · Una expulsada queda fuera de todo lo de la comunidad, también de sus quedadas públicas (2026-12-08)
- **Contexto:** BUG-160 (el `security-reviewer` de T66 vio que una expulsada podía volver a apuntarse a las quedadas públicas de la comunidad y entrar en su chat; no había decisión).
- **Decisión (Yago):** una usuaria expulsada (`BANNED`) de una comunidad queda **vetada en todo el contenido de esa comunidad**, quedadas públicas incluidas.
  1. No puede apuntarse, ponerse en lista de espera ni marcar «Puede que sí» en ninguna quedada de la comunidad: **403** «No puedes apuntarte a las quedadas de esta comunidad».
  2. No ve sus quedadas: la ficha (y su `.ics`, asistentes y chat) da el **404** de una que no existe, y no salen en el listado, la búsqueda, el mapa, «Próximas cerca de ti», el perfil de la organizadora ni la página de la comunidad. El Muro ya estaba vetado.
  3. Al expulsarla sale también de las quedadas públicas futuras de la comunidad y de su chat (la plaza pasa a la lista de espera), igual que de las «Solo miembros» (BUG-074).
  4. Salir de la comunidad por su cuenta **no** es una expulsión: conserva su plaza en las quedadas públicas.
- **Interpretaciones de Claude** (se confirman en la PR):
  - El 403 solo sale si la ficha la vería de no estar expulsada; si no, 404. Le dice que la han expulsado, como ya hace unirse a la comunidad (BUG-067).
  - Si era capitana y organizó quedadas firmadas por la comunidad, esas siguen (son de la comunidad), pero sin ella como asistente ni en su chat.
  - Sale también del chat de las quedadas ya celebradas que aún se puede leer (7 días); su asistencia («¿Fuiste?») no se toca.
  - «A quién seguir» no usa las quedadas de esa comunidad.
  - Ya no puede denunciar una quedada de esa comunidad (no la ve: 404).
  - La página web pública de una quedada (`/q/…`, sin sesión) no sabe quién la mira, así que no se puede vetar.
- **Consecuencias:** BUG-160 resuelto.

## D-079 · Perfil desplazable por secciones; seguidoras y siguiendo, públicos (2026-12-10)
- **Contexto:** revisión de Yago en #445 (T90). Ocultar seguidoras y siguiendo (D-072.1) no encaja, y las quedadas asistidas no deben ir junto a esos contadores.
- **Decisión (Yago):**
  1. **Los contadores de seguidoras y siguiendo son públicos siempre**, también en un perfil privado. Sustituye a D-072.1. **Las listas no cambian** (D-025, T23a): en un perfil privado solo las ven ella y sus seguidoras aceptadas.
  2. **El perfil pasa a ser desplazable, por secciones, sin pestañas ni filtros** (Publicaciones · Quedadas · Comunidades desaparecen), como la ficha de comunidad (D-053.5). La referencia **estructural, no visual**, es el perfil de Duolingo: al bajar, cada sección enseña un resumen y, si hay más, un botón para ver el detalle en su propia pantalla.
  3. **Quedadas a las que ha ido:** en su propia sección, con el número (público, D-072.2) y un botón a la lista. El botón solo lo ven ella y sus amigas (D-072.3). Nunca en la cabecera, junto a seguidoras y siguiendo.
  4. **Logros:** serán otra sección cuando existan (Q3). Mientras tanto no se reserva hueco ni se pone texto de relleno.
  5. **Las publicaciones pierden peso:** son una sección más, al final. Se acepta a cambio de un perfil más interesante.
- **Consecuencias:**
  - **T90** se queda con la API de asistidas (`attendedCount`, `canViewAttended`, `GET /api/users/{username}/events/attended`) y con las pantallas `/me/attended` y `/users/:username/attended`, sin enlace desde el perfil.
  - **T97** hace el perfil desplazable.
  - Sustituye al **brief P-2** (seguidoras «en segundo plano») y **P-3** (pestañas Recuerdos · Quedadas · Logros), y a la regla de pestañas de `DESIGN.md` §4 Perfil.
  - **BUG-166** (las recomendaciones dejaban deducir a quién sigue otra) se retira, porque ese dato vuelve a ser público.


## D-080 · Lanzamiento: fase cerrada en producción hacia el 21 de febrero y apertura pública el 8 de marzo de 2027 (2026-12-10)
- **Contexto:** Yago, al revisar el roadmap tras #445. Lo prioritario no es el patrocinio: es tener la app lista y pensada para las usuarias, y anunciarla oficialmente el **8 de marzo de 2027** (8M). Antes del anuncio, las comunidades principales de cada zona deben estar ya en uso por corredoras de confianza.
- **Decisión (Yago):**
  1. **Dos hitos:**
     - **Lanzamiento cerrado en producción hacia el 21 de febrero de 2027.** El registro sigue solo con invitación.
     - **Apertura pública el 8 de marzo**, con `REGISTRATION_MODE=OPEN`.
     - Las funcionalidades se **congelan hacia el 8 de febrero**: después, solo arreglos, pruebas y preparación.
  2. **Fase cerrada:**
     - la dueña de la asociación nombra a corredoras de confianza por zona;
     - cada una lleva la comunidad de su zona y la prepara;
     - la administración le da **códigos de invitación creados desde el panel** (un código por coordinadora, con un número máximo de usos) para que invite a unas pocas personas de su zona.
     - Las coordinadoras no generan sus propios códigos: así la dirección controla quién tiene cada uno.
     - Se comparten como **enlace** con el código ya puesto (T98).
  3. **Los datos de la demo del VPS se borran** antes del lanzamiento cerrado: cuentas, contenido e imágenes. Producción empieza vacía (T99).
  4. **Sin marca prevista:** la Fase C (T34, T91–T93) va **después del 8M**. Si apareciera una marca para el evento, se replanifica: T34 necesita revisión jurídica con semanas de margen.
  5. **La fecha manda sobre las puertas** de D-058.4 y D-074.5: las puertas A y B pasan a ser **métricas de seguimiento**, no condiciones para lanzar. La revisión del 2027-03-31 se mantiene como primera lectura de datos tras la apertura.
  6. **La release es la PWA.** La app nativa (D-051, T43, T44) se decide después del 8M y se usa como gancho del anuncio: «si funciona, habrá app nativa». No es un compromiso con fecha.
- **Confirmado por Yago en la revisión (2026-12-10):**
  7. **Comunidades de zona:** **la coordinadora invitada crea su comunidad** (queda como propietaria) y la prepara a su gusto. Después **la administración la verifica** con la solicitud de verificación de siempre (T33). Sin transferencias desde el panel. La regla de D-061.3 se cumple: la propietaria es una coordinadora nombrada por la dirección.
  8. **Sin invitación por enlace de quedada:** hasta el 8M, las usuarias nuevas entran **solo con código de invitación**. El enlace de una quedada pública no vale como invitación (deja sin efecto D-052.3). Desde el 8M el registro es abierto.
- **Consecuencias:**
  - `ROADMAP.md` gana la sección «Lanzamiento (D-080)», que manda sobre el orden unificado de D-074.
  - Tareas nuevas: **T98** (enlace de invitación) y **T99** (reinicio de producción y puesta en marcha de los dos hitos).
  - T74 se ejecuta **después** del reinicio, porque lo que se haga antes en el VPS se borra.
  - Modifica D-058.4, D-074.5, D-074.6 y D-052.3.
  - T76 deja de hacer falta para arrancar y pasa a la fase cerrada.

## D-081 · La comunidad elige su lugar y la zona se asigna sola (2026-12-11)
- **Contexto:** Yago, al revisar #454 (T82). Elegir la zona de una lista y pedir «Mi zona no está» obligaba a la administración a atender peticiones y no servía fuera de Vigo y Madeira. Modifica D-064.2–3.
- **Decisión (Yago):**
  1. **Lugar obligatorio al crear:** la comunidad elige su **municipio** con un buscador que sugiere primero lo cercano, o con «Usar mi ubicación». Se guardan el nombre del municipio (columna `city`), su provincia, su país y el **centro del municipio**. **Nunca la posición de la usuaria.**
  2. **La zona se asigna sola** en el backend: la zona activa más cercana cuyo radio contiene el centro del municipio. Al crear o editar una zona se reasignan todas las comunidades con lugar. Sin zona se puede crear, y la comunidad sigue en recomendaciones y descubrimiento si tiene lugar (allí donde ya se usa la distancia, se descubre por distancia). Las comunidades antiguas conservan la zona que les dio su nombre (V60) hasta que elijan lugar en sus ajustes.
  3. **Desaparece «Mi zona no está»:** sin tabla `zone_requests`, sin bandeja, sin API, sin exportación ni purga. Las zonas del panel se quedan, con el buscador de lugar. Representar una ciudad entera es la verificación de siempre (T33); no hay solicitud nueva.
  4. **Crear en dos pantallas:** la 1.ª con la foto arriba (es la cara de la comunidad), el nombre, la descripción y «Continuar»; la 2.ª con el lugar, las **comunidades cercanas** (de la misma zona o a menos de ~20 km, configurable; las verificadas primero) con «Unirme», y «Crear comunidad». No bloquea ni hace falta «Crear otra igualmente». Volver de la 2.ª a la 1.ª no pierde lo escrito. Sin textos que anuncien pasos.
  5. **Ajustes de la comunidad:** las capitanas cambian el lugar con el mismo selector.
- **Interpretación de Claude (a confirmar en la PR):**
  - El centro se guarda con 2 decimales (~1 km, como la zona de la usuaria en V48).
  - La distancia de «cercanas» es `asaltamontes.community.nearby-km` (20 por defecto). La misma distancia cuenta en las recomendaciones como «su ciudad» cuando la usuaria tiene zona con centro.
  - Cambiar la ciudad como texto suelto por la API (sin `place`) borra el centro y el país; la zona se queda.
- **Pendiente de Yago:** si una comunidad verificada que cambia de lugar conserva el sello (hoy lo conserva).
- **Consecuencias:** rehace T82 (#454): V60 sin `zone_requests` y con `latitude`, `longitude` y `country` en `communities`; `GET /api/places/communities`; desaparecen `GET /api/zones`, `GET /api/zones/{slug}/communities`, `POST /api/zones/requests` y `/api/admin/zone-requests`.

## D-082 · Sin tarjetas de quedada en el feed de Inicio: basta la franja horizontal (2026-12-15)
- **Contexto:** Yago, al revisar #463 (T59c) con el feed de Inicio delante: «¿Por qué en el feed hay dos quedadas en vertical? Solo quiero scroll horizontal. […] Con las quedadas recomendadas sirve.» Modifica V-2 del brief (tarjeta en el feed al publicarse y el día antes) y lo que T59c absorbía de T90 para Inicio.
- **Decisión (Yago):**
  1. En el feed de Inicio **no hay tarjetas de quedada verticales** intercaladas entre publicaciones, ni al publicarse ni el día antes («Mañana»). Las quedadas solo salen en la franja horizontal de recomendadas (T59b).
  2. «Es mañana» va en la pestaña Quedadas, delante del título del día («Mañana · martes, 16 de diciembre»).
- **Consecuencias:** `GET /api/feed` no cambia (sin `events`) y no existe `events.published_at` (la V65 de la PR se retira). Si más adelante se quiere avisar de una quedada nueva en Inicio, se hace dentro de la franja, no en el feed.

## D-083 · Solicitudes de mensaje: las desconocidas no entran directas a la bandeja (2026-12-22)
- **Contexto:** brief M-3 y guía de producto («bandeja de solicitudes para mensajes de desconocidas»), aplazados a fase 2 (BRIEF-GAP-ANALYSIS). Hoy, con «Todas» (D-018), cualquier chat privado entra directo con aviso por mensaje. Yago (2026-12-22) lo propone al hablar de T129: lo más restrictivo por defecto.
- **Decisión (Yago):** con `dm_policy = EVERYONE`, un chat privado nuevo de una **desconocida** llega como **solicitud**. Es conocida si ella la sigue, si comparten comunidad o si comparten quedada; en esos casos el chat entra directo. Mientras es solicitud: la emisora manda **un solo mensaje**; ella lo lee sin confirmación de lectura y sin enlaces activos, y puede **aceptar**, **eliminar** (sin aviso, y esa persona no puede volver a escribirle durante **30 días**, con el mismo 403 neutro que un bloqueo), **bloquear** o **denunciar**. Llega **un** aviso por solicitud («X quiere hablarte»), no uno por mensaje.
- **Consecuencias:** sustituye a D-018 en lo que significa «Todas» (el valor por defecto sigue siendo `EVERYONE`). `FOLLOWING`, `MUTUALS` y `NOBODY` no cambian. Los chats existentes no cambian. Los grupos siguen con `dm_policy` (T13). Se implementa en T130 (T130a backend, T130b frontend).

## D-084 · La interfaz en varios idiomas: español e inglés (2026-12-23)
- **Contexto:** Yago (2026-12-22) pidió poder cambiar el idioma de la aplicación, «al menos los básicos». Hasta ahora todo el texto estaba en español dentro de los componentes (D-011). Propuesta en la ficha T131 (#588); Yago la mergeó sin responder a sus cuatro preguntas, así que se aplica la propuesta. **Sustituye a D-011 solo en lo de la interfaz.**
- **Decisión:**
  1. La interfaz admite varios idiomas; **español** es el idioma por defecto y el de referencia (los textos nuevos se escriben primero en español). Código, identificadores, commits y `docs/ai/` siguen como en D-011.
  2. Idiomas: **español e inglés**. Otro idioma (p. ej. gallego) se añade, cuando Yago lo pida, como un archivo de traducción más.
  3. Librería: **`i18next` + `react-i18next`**, con los diccionarios en `frontend/src/i18n/{es,en}.json` y claves por pantalla. Un test falla si una clave está en un idioma y no en el otro.
  4. **Idioma inicial:** el que eligió en ese dispositivo; si no, el del navegador si es uno de los admitidos; si no, español. La elección en Ajustes → Idioma se guarda en el dispositivo (`localStorage`, también para las pantallas sin sesión) y en la cuenta (`user_profiles.locale`, devuelto en `GET /api/users/me`), y la de la cuenta manda al entrar en otro dispositivo. Fechas y números siguen al idioma de la interfaz; la zona horaria sigue siendo la del navegador (D-019).
  5. Los **textos legales** se quedan en español en todos los idiomas, con una línea que lo dice, hasta tener una traducción revisada.
  6. El **contenido de las usuarias** (publicaciones, nombres de quedadas, mensajes) no se traduce.
  7. Errores del servidor, push y correos en el idioma de la usuaria: en **T131c**, no en la primera entrega.
- **Consecuencias:** T131 en tres entregas (T131a base y Ajustes, T131b resto de pantallas, T131c servidor). Mientras no llegue T131b, las pantallas aún sin traducir siguen en español aunque se elija inglés. El panel de administración queda en español.
