# T60 — Enlace público de quedada con vista previa y registro desde el enlace

- **Estado:** en curso (T60a, T60b y T60c hechas; pendiente T60d, la imagen og generada: spec lista abajo)
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T58b (tarjeta). Sin sesión nunca se ve el punto exacto ni su nombre, solo la ciudad (D-056.3, sustituye a la dependencia de T61). T60b depende de T60a; T60c de T60b
- **Rama sugerida:** `feat/T60a-public-event-og`, `feat/T60b-public-event-page`, `feat/T60c-signup-from-event-link`, `feat/T60d-og-image`
- **Tamaño:** L (3 PRs)
- **Ajuste (D-080.8, 2026-12-10):** **T60c ya no hace del enlace una invitación** (sin `eventInvite`, sin tocar `AuthService`). Hasta el 8M solo se entra con código, y desde entonces el registro es abierto. T60c se queda en registrarse desde la ficha pública y volver a la quedada, que puede estar ya cubierto por `keepReturnTo`: compruébalo antes de programar. Lo que dice abajo sobre `eventInvite` queda sin efecto.
- **Brief:** V-5, S-2, §8.3. Decisiones: D-052.3, .4, D-023, D-012

## Objetivo
Que una quedada compartida por WhatsApp se vea bien en la vista previa, se abra sin cuenta y lleve a registrarse y apuntarse de un tirón. Es el bucle de captación del ciclo (paso 5 → paso 1).

## Contexto
- `ShareEventButton.jsx` comparte `${origin}/events/${publicId}`; la ruta `/events/:id` está dentro de las rutas con sesión (`app/router.jsx`).
- `frontend/nginx.conf` sirve la SPA; WhatsApp no ejecuta JavaScript, así que los `og:*` tienen que venir en el HTML.
- Registro solo por invitación (T25a: `INVITE_ONLY`, códigos en V30, `AuthService`/`AuthController`).

## Alcance

### T60a — Backend: lectura pública y HTML con Open Graph
- ~~**Visibilidad `PRIVATE`**~~ **descartada** (D-074.2): las visibilidades son `PUBLIC`, `COMMUNITY` y `FRIENDS` (T72). Nunca se implementó (V5 solo admite `PUBLIC`/`COMMUNITY`): no hay datos que migrar.
- `GET /api/public/events/{publicId}` sin autenticación, solo para quedadas **publicadas** con visibilidad `PUBLIC`. Las de comunidad (`COMMUNITY`) y los borradores dan `404`.
- DTO público reducido: título, tipo, fecha y zona, distancia, nivel, terreno, ritmo, «Nadie se queda atrás», plazas libres, **número** de apuntadas, organizadora **solo si es una comunidad oficial** («Quedada de Asaltamontes Vigo ✓»; si la organiza una persona, no se nombra: D-067.2, 2026-12-02) y **solo la ciudad**, nunca el punto (D-056.3). **Sin caras, nombres de asistentes ni lista de espera** (D-052.4).
- Ruta HTML `/q/{publicId}` servida por el backend (nginx la redirige con un `location` propio): devuelve el `index.html` de la SPA con los `og:title`, `og:description` («Sáb 7 de marzo · 9:30 · Castrelos · 8 km · Todos los niveles»), `og:image` y `og:url` ya escritos, escapados. Así sirve igual a WhatsApp y a la persona.
- `og:image`: imagen de 1200×630 generada en el servidor con la tarjeta (bloque de fecha, título, chips), cacheada por versión de la quedada. **Sin punto exacto en las quedadas personales** (S-2). Si se complica, primera versión con una imagen fija de marca y el texto en `og:*`, y la generada en una PR aparte.
- Límite por IP y caché HTTP corta; sin datos personales en los logs (BUG-146).
- `ShareEventButton` pasa a compartir `/q/{publicId}`.

### T60d — Imagen og generada (PR S/M, refinada 2026-12-23)

**Hoy.** `/q/{id}` lo sirve `PublicEventController.page` (`event/controller/PublicEventController.java:46-58`) con `PublicEventPage.of` (`event/service/PublicEventPage.java:38-68`): `og:image` es la imagen fija `{APP_BASE_URL}/icon-512.png` (línea 66) y `twitter:card` es `summary` (línea 56). Datos: `PublicEventService.find` (filtro `isPublic`: `SCHEDULED`, `PUBLIC`, organizadora activa y sin terminar) → `PublicEventDto`, que **no tiene** punto de encuentro, coordenadas ni personas. nginx ya manda todo `/q/` al backend (`frontend/nginx.conf:51`); Spring Security solo abre `/q/*` (`SecurityConfig.java:49`).

**Endpoint.** `GET /q/{id}/og.png` (sin sesión). Mismo `limiter.publicEventRead(ip)` (60/min por IP, `RateLimitProperties.publicEventReadsPerMinute`) y mismo `publicEvents.find(id)`. Si no es pública (comunidad, borrador, cancelada, borrada, terminada, UUID inválido): **404 sin cuerpo**, igual en todos los casos. nginx no cambia (lo cubre `location /q/`). Security: añadir `"/q/*/og.png"` al `permitAll` de la línea 49. Nada de `id` ni IP en logs (BUG-146).

**Generación.** Java2D + `ImageIO` (PNG) en el backend: sin dependencias nuevas; Spring Boot ya arranca con `java.awt.headless=true`. Descartado: navegador headless o servicio externo (CPU/RAM en la Pi, otra pieza que mantener).
- **Fuentes:** la imagen de ejecución es `eclipse-temurin:21` (Ubuntu, JDK completo), que trae `fontconfig` y **DejaVu Sans** (comprobado con `fc-list`, amd64; la imagen es multiarquitectura). La marca usa **Inter** (`global.css:98`), pero el frontend solo la tiene en woff2 (`@fontsource/inter`), que Java no lee. Se embebe **Inter Regular y Bold en TTF** en `backend/src/main/resources/og/fonts/` con su `OFL.txt` (SIL Open Font License 1.1, permite redistribuir empaquetada) y se carga con `Font.createFont` una vez. Así el resultado no depende de las fuentes del host ni del runner de CI. Si falla la carga, DejaVu Sans.
- **Composición** separada en dos piezas para poder testearla: `OgCardLayout.of(PublicEventDto)` (record con los textos ya formateados: día, mes, hora, título recortado, chips) y `OgImageRenderer.render(OgCardLayout)` → `byte[]`. El renderer **solo recibe el layout**, que sale del DTO público: el punto exacto no puede llegar ni por error.

**Contenido (1200×630, en español).**
- Fondo `#FFFFFF`; banda inferior `--action` `#137A8C` con el logo (`icon-512.png` copiado a `resources/og/`, a ~72 px) y «Asaltamontes Female» en blanco (blanco solo sobre `--action`, DESIGN.md §contraste).
- **Bloque de fecha** a la izquierda, como en la tarjeta (T58b): fondo `--time` `#FFA61A`, texto `#222`: «SÁB» / «7» grande / «MAR», y debajo la hora «9:30». En la zona horaria de la quedada (mismo cálculo que `PublicEventPage.description`).
- **Título** en Inter Bold `#222`, hasta 2 líneas con «…» (el título admite 120 caracteres). Debajo, si es oficial, «Quedada de {comunidad} ✓» en `#0F6574`.
- **Chips** (fondo `--action-soft` `#E3F2F4`, texto `--action-text` `#0F6574`): nivel (textos de `PublicEventPage.LEVELS`, mover a un sitio común), distancia («8 km», coma decimal), **ciudad** (`city`, nunca `meetingPointName` ni coordenadas: D-052.4, S-2, D-056.3) y, si aplica, «Nadie se queda atrás» en `--highlight` suave. Lo que no quepa en una fila se omite (sin tercera fila).
- **Sin** caras, nombres, número de apuntadas ni plazas libres (no hace falta y cambiaría la imagen con cada apuntada).

**Caché.**
- Clave = hash corto (SHA-256, 12 hex) de los campos del layout + una constante `LAYOUT_VERSION`. No se usa `Event.version` porque sube con cada cambio de la fila (p. ej. `attendeeCount`) y obligaría a re-renderizar sin que cambie nada visible.
- `PublicEventPage` escribe `og:image` = `{base}/q/{id}/og.png?v={hash}` y añade `og:image:width` 1200, `og:image:height` 630, `og:image:type` image/png, `og:image:alt` (título) y `twitter:card` = `summary_large_image`.
- Servidor: LRU **en memoria acotado** (`LinkedHashMap` con `removeEldestEntry`, 128 entradas, sincronizado) por `id+hash`. Nada en disco ni volumen nuevo (la imagen se rehace en ms si se pierde).
- HTTP: si `v` coincide con el hash actual, `Cache-Control: public, max-age=604800, immutable` + `ETag`. Sin `v` o con uno viejo, se sirve la actual con `max-age=60` (como el HTML). Editar la quedada cambia el hash y la URL; WhatsApp guarda su propia copia de la vista previa y eso no se puede invalidar (asumido).
- Tamaño: PNG de colores planos, **< 300 KB** (WhatsApp descarta imágenes mayores). El test lo comprueba. Si se pasa, JPEG calidad 0,85.
- CPU: medir en la Pi el render en frío (objetivo < 200 ms) y anotarlo en la PR. Con la caché y el límite por IP, el coste está acotado.

**Idioma.** La imagen va siempre en español, igual que el HTML de `/q/` (lo pide un crawler sin sesión, sin idioma fiable). El inglés (T131) queda **fuera de alcance**.

**Si falla el render** (excepción de AWT/fuente): se registra sin datos de la quedada y se responde `302` a `/icon-512.png`, para que la vista previa no se rompa.

**Criterios de aceptación T60d**
- [ ] Al compartir `/q/{id}` en WhatsApp sale la imagen grande con fecha, título y chips (comprobar a mano en la demo).
- [ ] `/q/{id}/og.png` de una quedada de comunidad, borrador, cancelada, terminada o inexistente da el mismo 404 sin cuerpo.
- [ ] La imagen no lleva el punto de encuentro, coordenadas, caras, nombres ni número de apuntadas.
- [ ] 1200×630, PNG, < 300 KB; editar el título cambia `?v=`; apuntarse no lo cambia.

**Tests T60d**
- Unit `OgCardLayoutTest`: textos de fecha en la zona de la quedada, recorte del título largo, chips presentes/ausentes según los campos, comunidad oficial sí / persona no.
- Unit `OgImageRendererTest`: decodifica con `ImageIO`, 1200×630, < 300 KB, píxel del bloque de fecha = `#FFA61A`; hash estable para el mismo layout.
- IT (`PublicEventIT`): 200 `image/png` con caché larga cuando `v` coincide; 404 idénticos por visibilidad/estado; el HTML de `/q/` lleva `og:image` con `?v=` y `summary_large_image`; una quedada personal con `meetingPointName` = «Calle Secreta 12»: el layout no contiene ese texto (assert sobre todos los textos del layout); el hash no cambia al apuntarse alguien y sí al editar el título.

### T60b — Frontend: ficha pública sin sesión
- Ruta `/q/:id` fuera de las rutas con sesión. Con sesión, redirige a `/events/:id`.
- Sin sesión: la tarjeta y la ficha en modo lectura (variante sin caras), sin mapa del punto (solo la ciudad, D-056.3) y un único botón «Voy» que lleva a registrarse.
- Banner discreto con la promesa («Encuentra con quién salir a correr esta semana») y «Ya tengo cuenta».

### T60c — Registrarse desde el enlace y completar el apuntado
- **Hecho (2026-12-15):** ya lo cubría `keepReturnTo`/`returnTo` de T60b, sin tocar `AuthService` (D-012, D-080.8). «Voy» y «Ya tengo cuenta» llevan `state.from = /events/{id}`; el registro por email, el de Google (cuenta nueva por `RegisterFromGoogle`, cuenta existente por `PublicOnlyGuard`) y el login vuelven a la quedada, y el paso login ↔ registro conserva el destino. Apuntarse no exige email verificado, así que «Voy» funciona en la ficha nada más entrar. T60c solo añade los tests que faltaban (`Login.test.jsx` y el paso registro → login). Lo de abajo sobre `eventInvite`, apuntado automático y límites por quedada queda sin efecto.
- El enlace de una quedada **pública** vale como invitación (D-052.3): el registro (email y Google) acepta, en lugar del código, un `eventInvite` que es el `publicId` de una quedada `PUBLIC` publicada y futura. Los de quedadas `PRIVATE` o `COMMUNITY` no valen.
- Se **extiende** `AuthService` en el sitio, como el código de invitación (D-012): mismo camino, otra fuente de invitación. Se guarda de dónde vino el alta para la medición (`registro_desde_enlace`, T69).
- Tras verificar el email (o al volver de Google), se completa el apuntado a esa quedada y se abre su ficha. Si se ha llenado, entra en la lista de espera y se le dice.
- Límites: los de registro de siempre (3/min por IP) y un máximo de altas por quedada y día (configurable) para que un enlace filtrado no abra el registro sin control.

## Fuera de alcance
Enlaces de invitación de quedadas privadas para gente ya registrada (siguen funcionando como hoy), onboarding (Fase 2).

## Criterios de aceptación
- [ ] Al pegar el enlace en WhatsApp sale la vista previa con título, fecha, lugar e imagen (V-5).
- [ ] Sin sesión, ni el API ni el HTML ni la imagen contienen caras, nombres de asistentes ni el punto exacto de una quedada personal (D-052.4, S-2).
- [ ] Una quedada de comunidad, un borrador o una cancelada pasada no se pueden ver sin sesión.
- [ ] Desde el enlace de una quedada pública se puede crear cuenta sin código y queda apuntada (o en lista de espera) al terminar.
- [ ] El enlace de una quedada privada no sirve como invitación.

## Tests requeridos
- Integración: DTO público sin campos personales (test que falle si se añade uno); `404` por visibilidad y estado; HTML con `og:*` escapados (título con comillas y `<script>`); registro con `eventInvite` válido, privado, de comunidad, pasado y con límite agotado.
- Frontend: ruta pública con y sin sesión; flujo de registro hasta el apuntado.

## Notas y riesgos
- **Toca la autenticación** (T60c) y datos personales (T60a): `security-reviewer` en las dos, y spec de T60c con el OK de Yago antes de programar (D-012).
- La imagen generada en el servidor añade CPU: medir en la Pi o el VPS y cachear (T60d).
- T60d no toca autenticación; sí datos públicos de quedadas: `security-reviewer` breve sobre el endpoint y el layout.
