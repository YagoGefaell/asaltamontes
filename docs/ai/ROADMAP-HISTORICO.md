# Roadmap — histórico de fases anteriores

Fases y rondas anteriores al orden actual, movidas desde [`ROADMAP.md`](ROADMAP.md) sin cambios (T100 y, el 2026-12-17, la reordenación «Ahora») para que el roadmap que se lee en cada sesión sea corto. Lo que sigue abierto aparece en `ROADMAP.md` → «Ahora». Al final de este archivo están los órdenes superpuestos anteriores (Fase Q1, Lanzamiento D-080, Orden unificado, UI de la auditoría, bugs sueltos), conservados por sus dependencias y notas; **no mandan**.

## Paso 0 — Hotfix crítico (antes que nada)

| # | Tarea | Depende de | Notas |
|---|---|---|---|
| BUG-001 | [Comprobar participante al enviar mensajes](bugs/BUG-001-chat-send-without-membership.md) | — | PR mínima `fix/BUG-001-chat-membership-check`: solo la comprobación y un test. El resto del endurecimiento del chat va en T09. Puede ir en paralelo con T01; si T01 no está mergeada, el test va en la misma PR con la infraestructura mínima necesaria. |

## Fase 0 — Cimientos (nada de funcionalidades hasta que esto esté)

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T01 | [Infraestructura de tests + CI que los ejecuta](tasks/T01-test-infrastructure.md) | — | T03, T07 | BUG-037 |
| T02 | [Flyway y baseline del esquema actual](tasks/T02-flyway-baseline.md) | T01 | T03, T04, T07 | BUG-005 |
| T03 | [Configuración por perfiles, logs, Actuator](tasks/T03-config-profiles.md) | — | T01, T02, T04 | BUG-004, BUG-026, BUG-029 |
| T04 | [Manejo de errores unificado](tasks/T04-error-handling.md) | T01 | T02, T03 | BUG-010, BUG-011, BUG-036 |
| T05 | [Higiene de entidades, unicidad de username e índices](tasks/T05-entities-indexes.md) | T02 | T06 | BUG-008, BUG-009 |
| T06 | [Endurecimiento de autenticación](tasks/T06-auth-hardening.md) | T02, T04 | T05 | BUG-002, BUG-003, BUG-023, BUG-024, BUG-032, BUG-033 |
| T07 | [Infra del servidor privado: proxy, compose, deploy, backups](tasks/T07-server-infra.md) | — | T01–T06 | BUG-027, BUG-028 |
| T08 | [Actualizar PostgreSQL 13 → 17](tasks/T08-postgres-upgrade.md) | T02, T07 | — | BUG-028 (parte) |

## Fase 1 — Chat (prioridad 1)

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T09 | [Seguridad y corrección del chat](tasks/T09-chat-security.md) | T02, T04 | T10 (apilada) | BUG-001, BUG-016, BUG-017, BUG-018, BUG-019, BUG-021, BUG-022, BUG-030 |
| T10 | [Paginación por cursor del historial](tasks/T10-chat-pagination.md) | T09 | T11 | BUG-020 |
| T11 | [Reconexión WebSocket con token renovado](tasks/T11-ws-reconnect.md) | T09 | T10 | BUG-018 (parte front) |
| T12 | [Gestión de grupos de chat](tasks/T12-group-management.md) | T09 | T13 | — |
| T13 | [Bloqueos y control de quién puede escribirte](tasks/T13-blocking.md) | T09 | T12 | — |

## Fase 2a — Comunidades: base sólida

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T14 | [Corrección de comunidades (slug, ordenación, errores, paginación)](tasks/T14-communities-fixes.md) | T02, T04 | Fase 1 | BUG-012, BUG-013, BUG-014, BUG-015, BUG-035, BUG-045, BUG-046, BUG-047 |

## Fase 3 — Quedadas / eventos (prioridad 2)

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T15 | [Eventos: modelo y API](tasks/T15-events-api.md) | T14 | T17 | — |
| T29a | 🔍 [Sistema de diseño: tokens y componentes base](tasks/T29-design-system.md) | T01 | T15 | — |
| T16 | [Eventos: frontend (lista, detalle con mapa, crear)](tasks/T16-events-frontend.md) | T15, T29a | T17 | — |

## Transversal — necesario para una demo creíble

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T17 | [Almacenamiento de imágenes (sistema de archivos tras `MediaStorage`)](tasks/T17-media-storage.md) | T07 | T15, T16 | — |
| T18 | [Notificaciones en tiempo real](tasks/T18-notifications.md) | T09, T15 | T19 | — |

## Seguridad de identificadores (D-021)

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T30 | [Identificadores públicos (UUID v7) y cursores opacos](tasks/T30-public-ids.md) | — | T17 | — |

**Cuándo:** lo antes posible y antes de T18, T12 y T22. Mientras tanto, todo recurso nuevo que se exponga nace ya con `public_id`.

## Fase 2b / 3b — Comunidades y eventos completos

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T19 | 🔍 [Gestión y moderación de comunidades + comunidades privadas](tasks/T19-community-moderation.md) | T14, T18 | T20 | — |
| T20 | 🔍 [Chat de comunidad](tasks/T20-community-chat.md) | T12, T14 | T19 | — |
| T21 | 🔍 [Chat de evento, recordatorios y .ics](tasks/T21-event-chat-reminders.md) | T12, T16, T18 | T22 | — |
| T22 | 🔍 [Muro de comunidad y Home con feed real](tasks/T22-community-feed.md) | T14, T17 | T21 | — |

## Fase 4 — Seguridad de la comunidad, cuentas y demo privada

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T23 | 🔍 [Privacidad de perfil, denuncias y panel de moderación](tasks/T23-privacy-reports.md) | T13, T18 | T24 | BUG-034 |
| T24 | 🔍 [Verificación de email, reset de contraseña, borrar/exportar cuenta](tasks/T24-account-lifecycle.md) (+ **T24f** cambiar contraseña desde Ajustes) | T06 | T23 | BUG-025 |
| T25 | [Invitaciones para la demo y páginas legales](tasks/T25-invites-legal.md) — spec refinada en 5 sub-PRs: **T25a** invitaciones (backend), **T25b** front + admin, **T25c** páginas legales y aceptación, **T25d** feedback, **T25e** copia externa de backups (sustituida por T07c3, D-029) | T24 (T23c3 para T25d; T07b/T17c para T25e) | T26 | — |
| T07c | [Demo pública en un VPS con dominio y HTTPS](tasks/T07c-public-vps.md) (T07c1–c4; parte de Yago en [`PRODUCTION_SETUP.md`](PRODUCTION_SETUP.md), D-029). **Va primero en esta fase** | T07a, T07b | T25d, T23d2 | BUG-041 |
| T26 | [PWA instalable](tasks/T26-pwa.md) (T26a–d; T26d y las pruebas reales necesitan T07c) | T07c (solo verificación) | T25, T27 | — |
| T27 | [Observabilidad (Sentry, métricas, uptime)](tasks/T27-observability.md) (T27a–e; Sentry cloud UE, D-043: T27b → T27c con `security-reviewer`) | T03 | T26 | — |
| T28 | 🔍 [Pruebas de carga con k6 y tuning](tasks/T28-load-testing.md) | T10, T15, T07 | — | — |

La demo sale en dos hitos (Yago, 2026-11-11). El VPS ya funciona y se despliega a mano (D-029, T07c1–c2); Resend, Google con la cuenta de la asociación y los textos legales (T25) están listos.

**🏁 Hito 1: Demo cerrada**: arranca en cuanto estén las copias externas.
- **T07c3**: copias externas cifradas (restic → Storage Box) y restauración probada desde ellas.
- **T07c4**: puesta en marcha (checklist de salida, privacidad con Hetzner como encargado).
- **T27d**: monitor externo de la app y latido de la copia nocturna.
- **Despliegue** en el VPS de `main` con todo lo anterior (`scripts/deploy/deploy-public.sh`).
- **Checklist de salida de [`PRODUCTION_SETUP.md`](PRODUCTION_SETUP.md)** cumplido (lo marca Yago) y Yago da el OK.

**Hito 2: Demo ampliada**: antes de invitar a más gente.
- **T27b/T27c**: errores a Sentry (backend y frontend, sin PII).
- **T28**: pruebas de carga con k6 y tuning, ya con usuarias reales en el VPS. Hay que acordar dónde se lanzan: ventana con cuentas de prueba separadas o un entorno aparte, y no vaciar la BD.
- **T26d**: verificación de la PWA en móviles reales contra el VPS.

## Siguiente bloque (2026-11-16): avisos, administración y despliegue

Acordado con Yago el 2026-11-16 (D-040, D-041, D-042). Va por delante de la app nativa.

| # | Tarea | Depende de | Paralelizable con | Notas |
|---|---|---|---|---|
| T45 | [Cuenta de administración oculta, creada en el despliegue](tasks/T45-staff-admin-account.md) (T45a backend → T45b front; T45c TOTP opcional) | — | T42a, T47 | Toca la autenticación: `security-reviewer` |
| T42 | [Avisos push con Web Push en la PWA](tasks/T42-web-push.md) (T42a → T42b → T42c → T42d) | T18 | T45, T47 | OK de Yago; `security-reviewer` en a–c |
| T46 | [Panel: estado del servicio y usuarias](tasks/T46-admin-service-dashboard.md) (T46a ∥ T46b → T46c) | T45a (T46c: T45b) | T42 | `security-reviewer` en a–c. Email solo en el detalle (confirmado). Ajuste de la política de privacidad en T46a |
| T47 | [Imágenes en GHCR y despliegue por versión](tasks/T47-ghcr-images.md) (T47a → T47b) | — | T42, T45 | CI/infra: probar el workflow en la rama |
| T48 | 🔍 [Preparar el backend para varias réplicas](tasks/T48-horizontal-scaling-readiness.md) | T47, T28 | — | **Solo spec**: no implementar sin el OK de Yago |

**Orden sugerido:** T45a → T42a → T42b → T45b → T42c → T46a → T46b → T46c → T42d → T47a → T47b. Respetar el límite WIP (WORKFLOW §4): si hay 4 PRs sin revisar, refinar specs o hacer bug hunting.

## App móvil nativa y beta (después de lanzar la demo, D-037)

> **En pausa (D-051, 2026-11-30):** la PWA vuelve a ser la plataforma activa hasta cerrar la Fase Q1. T43 y T44 no se empiezan; al cerrar Q1 se decide si se retoman.

La demo sale con la PWA. Desde entonces la PWA solo recibe arreglos, y el trabajo nuevo va a la app de React Native (Expo). **Excepciones (2026-11-16):** los avisos por Web Push (T42, D-040) y el panel de administración (T45b, T46c) se hacen en la PWA; T42 se ha movido al «Siguiente bloque».

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T44 | 🔍 [Autenticación para clientes móviles](tasks/T44-mobile-auth.md) — **esperar el OK de Yago antes de programar** (D-012). No hace falta para la PWA (D-040): espera a T43 | — | — | — |
| T43 | 🔍 [App móvil con React Native (Expo)](tasks/T43-mobile-app-expo.md) (fases: base y acceso → chat → notificaciones y push → testers → quedadas → comunidades y feed → resto → tiendas) | T44 (acceso), T42a–b (push) | T42c–d | — |

**Hito: app con las testers** = T43 hasta la fase de testers (acceso, chat, notificaciones con push) en TestFlight y en la prueba interna de Google Play.
**Hito: PWA congelada** = la app iguala a la PWA; la web se queda en lo mínimo (D-037 punto 5).

## Después de la demo (no planificado al detalle)

- ~~Perfeccionar el pipeline~~ → imágenes en GHCR: [T47](tasks/T47-ghcr-images.md) (D-042). Lo que queda de la idea original (Yago, 2026-10-21): p. ej. imágenes construidas en CI y publicadas en GHCR, deploy por tag/imagen en lugar de build en el servidor, rollback automático si el healthcheck falla, smoke tests tras el deploy, escaneo de dependencias (Dependabot/OWASP). Hasta entonces, T07 solo hace las mejoras mínimas de `deploy.yml`.
- Varias réplicas del backend (relay STOMP con RabbitMQ, rate limit en Redis, ShedLock, media en S3): [T48](tasks/T48-horizontal-scaling-readiness.md) (D-042). Sin XMPP ni k3s por ahora.
- Migración a hosting (VPS público/gestionado), CDN para imágenes (Cloudflare R2). Intención de Yago (2026-11-03): un VPS para la beta, en un subdominio del dominio ya comprado (p. ej. `app.<dominio>`).
- Monetización: perfiles de marca, posts y eventos patrocinados, ventajas para usuarias y cifras agregadas para marcas, según los principios de D-028. Primero el marco legal: [T34](tasks/T34-monetization-legal.md).
- GPX de rutas, integración con Strava.

## Pulido de UI (intercalado)

T29b+ (una PR por pantalla, ver [T29](tasks/T29-design-system.md)): se hacen cuando el límite WIP bloquea PRs de backend o al cerrar cada fase.

**Segunda ronda (2026-10-27)**: T29c → T29d → T29e → T29f → T29g → T29h, siguiendo [`DESIGN.md`](DESIGN.md). Prioridad alta, por delante de nuevas pantallas: las pantallas nuevas (T19b+, T20, T21) se hacen ya con la guía. T29g (barra inferior: Inicio · Buscar · Quedadas · Comunidades · Perfil; Notificaciones y Mensajes con contador en la cabecera de Inicio) tiene el OK de Yago (2026-10-27). [T31](tasks/T31-backend-for-ui.md) (backend para la UI) va por delante de T29f y T29h.

**Tercera ronda (2026-10-29, revisión de Yago)**: T29j → T29s; T29s (sin pop-ups) puede ir primero ([T29](tasks/T29-design-system.md), «Tercera ronda»). **Va por delante de T22b/c** (decisión de Yago): son arreglos pequeños que se notan mucho. T22a2 (backend) puede ir en paralelo.

**Quinta ronda (2026-11-04, Yago con la app instalada en el móvil)**: T29v → T29ag ([T29](tasks/T29-design-system.md), «Quinta ronda»): arreglos pequeños de uso en el móvil (barra inferior en formularios, menús flotantes, chat, Ajustes, Moderación, flechas atrás). T29ad es backend (borrar mis mensajes, D-030).

**Sexta ronda y tareas de producto (2026-11-04, Yago)**: T29al–T29an (cabecera de Inicio, Ajustes de usuaria y de comunidad), [T36](tasks/T36-data-cache.md) (caché y sincronización entre pantallas, D-031), [T37](tasks/T37-chat-write-mode.md) (chats en los que solo escribe la moderación, D-033) y [T38](tasks/T38-community-posts-as-community.md) (publicaciones firmadas por la comunidad, D-032). Orden sugerido: T29al → T38 → T37 → T29am/T29an → T36 (la más grande, por partes).

**Séptima ronda (2026-11-06, Yago con la app en el móvil)**: [T40](tasks/T40-notifications-grouping.md) (notificaciones por fechas, solicitudes de seguimiento en su pantalla y acciones repetidas agrupadas; T40b → T40a → T40c), T29ap (modo oscuro negro y feed sin divisorias), T29aq (quitar el interruptor del chat de comunidad), T29ar (mensaje destacado al abrir su menú), T29ae ampliada (compositor del chat anclado abajo en iPhone) ([T29](tasks/T29-design-system.md), «Séptima ronda») y los bugs BUG-105 y BUG-106. Orden sugerido: BUG-105 → T29ae → BUG-106 → T29aq → T29ar → T29ap → T40. A futuro, [T41](tasks/T41-edit-messages.md) (editar mensajes, D-034).

**Octava ronda (2026-11-18, Yago con la app instalada en iPhone)**: [T49](tasks/T49-push-delivery-and-badge.md) (los avisos push no llegan, BUG-143, y globo en el icono, D-046), [T49c](tasks/T49c-push-diagnostics.md) (diagnóstico y robustez del push: log y métricas por envío, aviso de prueba, diagnóstico en Ajustes; a Yago no le llega ningún aviso al iPhone y no hay observabilidad), T29at–T29ax ([T29](tasks/T29-design-system.md), «Octava ronda»: cabeceras negras sin línea, perfil sin «@» y otro icono de ajustes, publicaciones sin caja, contadores más pequeños, sugerencias intercaladas), [T52](tasks/T52-remove-running-level.md) (fuera el nivel, D-045), [T51](tasks/T51-events-mine-and-calendar.md) (Quedadas: «Todas | Mías» y calendario), [T53](tasks/T53-explore-mosaic-and-viewer.md) (Buscar: mosaico por proporción y visor con scroll) y [T50](tasks/T50-comment-likes.md) (me gusta en comentarios). **Orden:** T49a → T49b → T49c1 → T49c2 → T29at → T29au → T29av → T29aw → T29ax → T52a → T51a → T51b → T53a → T53b → T53c → T50a → T50b; T52b (docs) cuando haya hueco WIP. `security-reviewer` en T49a/b y T50a. La prueba real de T49 la hace Yago en el VPS con el iPhone.

**Novena ronda (2026-11-19, Yago revisando la app)**: [BUG-147](bugs/BUG-147-chat-keyboard-covers-and-closes.md) (en el chat, el teclado tapa los últimos mensajes y se cierra al enviar), [T54](tasks/T54-chat-message-times.md) (la hora en el globo y separadores solo con el día), [T55](tasks/T55-notifications-audit.md) (revisión de campana, push y globo del icono, con WhatsApp e Instagram como referencia) y [T56](tasks/T56-events-past-and-views.md) (quedadas: nada de apuntarse a las pasadas, fuera la lista, otro filtro «Mías» y el calendario centrado). **Orden:** BUG-147 → T56a → T54 → T56b → T55a (informe, hecho). Tras las respuestas de Yago (2026-11-20, D-047–D-050): T55d → T54 → T56b → T55c (silenciar) → T55b (banner) → T55e (me gusta)

## Descubrimiento y confianza (después de T22)

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T32 | 🔍 [Recomendaciones con puntuación (comunidades, quedadas, usuarias, publicaciones)](tasks/T32-recommendations.md) | T22, T23a, T13 (T29l descartada) | T33 | — |
| T33 | 🔍 [Comunidades verificadas](tasks/T33-verified-communities.md) | T23 (panel de moderación) | T32 | — |

Specs refinadas (2026-11-01), pendientes de las preguntas de Yago. Orden recomendado: T33a → T32a ∥ T32b → T33b → T32c → T32d (T32e solo si Yago decide dónde se ven las quedadas recomendadas).

---

# Órdenes anteriores a «Ahora» (movidos el 2026-12-17)

> Casi todo lo de aquí está hecho; el estado real de cada tarea está en su ficha. Lo vigente está en [`ROADMAP.md`](ROADMAP.md) → «Ahora». Los títulos pasan un nivel hacia abajo.

### Cómo leer esto

- Las tareas se ejecutan **en el orden de la tabla** salvo que las dependencias permitan paralelizar.
- "Paralelizable con" indica qué puede ir en PRs simultáneas sin pisarse.
- Las tareas marcadas con 🔍 tienen spec de alto nivel: **el primer paso es refinarla** (completar alcance, archivos y criterios) y esa spec refinada va en la propia PR, o en una PR `docs/` previa si cambia el alcance.

### Fase Q1 — La quedada en el centro (brief del 2026-11-30, prioridad actual)

> **Referencia:** [`BRIEF-2026-11-30-quedadas.md`](BRIEF-2026-11-30-quedadas.md) y D-051/D-052. Análisis de diferencias y reconciliación de tareas: [`BRIEF-GAP-ANALYSIS.md`](BRIEF-GAP-ANALYSIS.md). **Este bloque va antes que todo lo demás**, salvo bugs críticos y feedback de PRs. Las fases del brief se llaman aquí **Q1–Q5** para no confundirlas con las fases antiguas de este roadmap.
> **Orden (D-052.18):** primero lo que valida el ciclo cuanto antes: validación al publicar, tarjeta única, franja de próximas y enlace público. Los refactors grandes, después. Las tareas con maqueta (UX-23) esperan a que Yago valide T58a.

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T58a | [Propuesta visual y sistema de diseño](tasks/T58-design-proposal-and-event-card.md) (docs, maquetas) | — | T57a, T57b | — |
| T57a | [Quedada: campos nuevos y nivel de vuelta](tasks/T57-event-model-and-publish-rules.md) | — | T58a | — |
| T57b | [Borradores y validación al publicar](tasks/T57-event-model-and-publish-rules.md) + migración de futuras sin punto (`security-reviewer`) | T57a | T58a | BUG-151 |
| T57c | [Formulario actual con los campos nuevos y «qué falta»](tasks/T57-event-model-and-publish-rules.md) | T57b | — | — |
| T58b | [Tarjeta de quedada única y fechas con año](tasks/T58-design-proposal-and-event-card.md) | T58a validada, T57a | T59a | BUG-149 |
| T59a | [Zona de la usuaria y quedadas próximas (backend)](tasks/T59-home-upcoming-and-feed-cards.md) (`security-reviewer`) | T57b | T58b | — |
| T59b | [Franja «Próximas cerca de ti» en Inicio](tasks/T59-home-upcoming-and-feed-cards.md) | T58b, T59a | T61 | — |
| T61 | [El punto exacto y quién lo ve](tasks/T61-approximate-meeting-point.md) (D-056: sin zona aproximada) | — | T59b | — |
| T60a | [Lectura pública y Open Graph](tasks/T60-public-event-link.md) (`security-reviewer`; sin sesión nunca el punto exacto, D-056.3) | T58b | T62a | — |
| T60b | [Ficha pública sin sesión](tasks/T60-public-event-link.md) | T60a | T62a | — |
| T60c | [Registro desde el enlace](tasks/T60-public-event-link.md) — **toca la autenticación: OK de Yago a la spec antes de programar** (D-012) | T60b | — | — |
| T62a | [«Puede que sí»](tasks/T62-event-detail-and-attending.md) | T57b | T60a | — |
| T62b | [Ficha de quedada](tasks/T62-event-detail-and-attending.md) | T58b, T62a | T59c | — |
| T59c | [«Mañana» en Quedadas y «En curso» (sin tarjetas en el feed, D-082)](tasks/T59-home-upcoming-and-feed-cards.md) | T59a | T62b | — |
| T59d | [Aviso V-3 a las miembros](tasks/T59-home-upcoming-and-feed-cards.md) | T57b | T59c | — |
| T69a | [Eventos de producto](tasks/T69-product-analytics.md) (`security-reviewer`) | T57b, T62a | T69b | — |
| T69b | [Política de privacidad](tasks/T69-product-analytics.md) (docs, la valida Yago) | — | T69a | — |
| T63 | [Barra con texto y menú «+ Crear»](tasks/T63-nav-and-create-menu.md) | T58a validada | T69a | — |
| T72 | [Quedada personal «Solo mis seguidoras»](tasks/T72-followers-only-events.md) (D-057; `security-reviewer`, migración) | T61 | T73 | — |
| T73 | [Elegir quién organiza la quedada](tasks/T73-who-organizes-picker.md) (D-057) | T61 | T72 | — |
| T71 | [La flecha «atrás» siempre lleva a algún sitio](tasks/T71-back-fallback.md) (arreglo de uso; Yago desde una notificación) | — | cualquiera | — |
| T64a | [Crear quedada en 3 pasos](tasks/T64-guided-event-creation.md) | T57c, T58b, T63 (y los textos de T61) | T65a | — |
| T64b | [«Duplicar» («Repetir la última» descartada)](tasks/T64-guided-event-creation.md) | T64a | T65a | — |
| T65a | [Ficha de comunidad](tasks/T65-community-page-and-wall.md) | T58b | T64 | — |
| T65b | [Muro](tasks/T65-community-page-and-wall.md) (`security-reviewer`) | T65a | T66 | — |
| T65c | [Chat de comunidad archivado](tasks/T65-community-page-and-wall.md) (`security-reviewer`) | — | T65a | — |
| T66 | [Fusionar comunidades](tasks/T66-merge-communities.md) (`security-reviewer`; la fusión de Vigo la ejecuta Yago) | T65c | T65b | — |
| T67 | [Mensajes: «Quedadas · Privados»](tasks/T67-messages-inbox-filter.md) | T65c | T68 | — |
| T68 | [Denunciar en todas partes](tasks/T68-report-everywhere.md) | T62b | T67 | — |
| T69c | [Métricas en el panel y marca V-6](tasks/T69-product-analytics.md) (`security-reviewer`) | T69a | T70 | — |
| T70 | [Aplicar el sistema de diseño](tasks/T70-design-system-rollout.md) (varias PRs) | T58a, pantallas anteriores | T69c | — |

**Criterio de salida de Q1** (brief §9): una quedada semanal fija en Vigo durante 4 semanas seguidas, con 3 o más asistentes cada vez y sin ningún post de texto que la duplique, y la prueba UX-24 superada (3–5 usuarias de la beta, al menos una principiante; la organiza Yago). **No se empieza Q2 sin el OK de Yago** (y al cerrar Q1 se decide si se retoma React Native, D-051).

**Q2–Q5** (sin fichas todavía): Explorar con mapa vectorial, onboarding, Inicio completo, después de la quedada, comunidades por zona, perfil de corredora, solicitudes de mensaje, recurrencia (Q2) · logros, retos y carreras (Q3) · Strava (Q4) · app nativa (Q5). Ver el brief §9.

### Lanzamiento: fase cerrada hacia el 21 de febrero y apertura el 8 de marzo de 2027 (D-080)

> **Manda sobre el orden unificado de abajo.** Prioridad: una app bien hecha para las usuarias, en uso real por corredoras de confianza antes del anuncio del 8M. El patrocinio va después.
> **Congelación hacia el 8 de febrero:** después solo hay arreglos, pruebas y preparación. Si no da tiempo, se recorta **desde el final del bloque 1**, nunca del bloque 2.
> Las puertas A y B se siguen como métricas, no como condición (D-080.5). Límite WIP de siempre (2–3 PRs abiertas).

#### 1. Producto para la fase cerrada (hasta ~8 feb), en este orden
| # | Tarea | Depende de | Paralelizable con | Notas |
|---|---|---|---|---|
| 1 | [T98 Enlace de invitación](tasks/T98-invite-link.md) | — | T77 | S. La única forma de entrar hasta el 8M (D-080.8) |
| 2 | [T77 ✓ de la cuenta de la asociación](tasks/T77-official-account-badge.md) | T75 (hecha) | T98 | `security-reviewer`. Las comunidades de zona las crea cada coordinadora y se verifican con T33 (D-080.7) |
| 3 | [T82 Zonas de comunidad](tasks/T82-community-zones.md) | — | T59c | Las zonas de arranque las da la dirección |
| 4 | [T59c «Mañana» en Quedadas y «En curso» (sin tarjetas en el feed, D-082)](tasks/T59-home-upcoming-and-feed-cards.md) | T59a (hecha) | T82 | Lo primero que ve cada invitada |
| 5 | [T65a/b Ficha de comunidad y muro](tasks/T65-community-page-and-wall.md) | T75, T58b | T80 | `security-reviewer` en T65b. Lo que preparan las coordinadoras |
| 6 | [T80a/b/c Series](tasks/T80-recurring-events.md) | T79, T64a | T65 | La quedada semanal de cada zona |
| 7 | [T68 Denunciar en todas partes](tasks/T68-report-everywhere.md) | T62b | T87 | Seguridad antes de abrir |
| 8 | [T87 Primera quedada sin miedo](tasks/T87-first-event-without-fear.md) | T79, T62b | T68 | Para las nuevas que traiga el 8M |
| 9 | [T97 Perfil desplazable](tasks/T97-scrollable-profile.md) | T90 | T70 | D-079. Maqueta antes de programar |
| 9b | [T101 Primeros pasos: foto y presentación](tasks/T101-profile-starter-goals.md) | T86a, T97 (hechas) | T70, T68, T87 | M. Que las que lleguen con el 8M no tengan el perfil vacío. Amplía la tarjeta de T86a, no crea otra. Preguntas a Yago en la ficha |
| 10 | [T70 a/c/d Aplicar el sistema de diseño](tasks/T70-design-system-rollout.md) | pantallas anteriores | T97 | Repaso final de pantallas |

#### 2. Producción lista (en paralelo, antes del ~21 feb; casi todo lo ejecuta Yago)
| Tarea | Qué falta |
|---|---|
| [T28 Pruebas de carga](tasks/T28-load-testing.md) | Ejecutarla contra el VPS, informe y ajustes. **Antes del reinicio** de T99 |
| [T27 Observabilidad](tasks/T27-observability.md) | `SENTRY_DSN` en el VPS y monitor externo (T27d) |
| [T26d PWA en móviles reales](tasks/T26-pwa.md) | Prueba en iPhone y Android contra el VPS |
| [T07c4](tasks/T07c-public-vps.md) | Checklist de salida de `PRODUCTION_SETUP.md` |
| [T69b Política de privacidad](tasks/T69-product-analytics.md) | Texto (lo valida Yago) y `TERMS_VERSION` en el despliegue del lanzamiento (D-074.7) |
| [T99 Puesta en marcha](tasks/T99-launch-runbook.md) | Reinicio de datos, comunidades de zona y códigos (incluye [T74](tasks/T74-launch-setup.md)) y la apertura del 8M |

#### 3. Durante la fase cerrada (21 feb – 8 mar)
Arreglos de lo que encuentren las coordinadoras, primero. Si hay hueco, en este orden:
1. [T76 Coordinadoras](tasks/T76-coordinators-panel.md): que la administración pueda cambiar o retirar capitanas en las comunidades verificadas (D-061.2). `security-reviewer`.
2. ~~[T60c Registro desde el enlace](tasks/T60-public-event-link.md)~~ **hecha**: ya lo cubría `keepReturnTo` (T60b); solo tests (D-080.8).
3. [T69c Métricas](tasks/T69-product-analytics.md): medir la apertura.
4. [T67 Mensajes «Quedadas · Privados»](tasks/T67-messages-inbox-filter.md).
5. [T84 Etiquetas y filtros](tasks/T84-event-tags-filters.md).

#### 4. Después del 8M
- **Producto:** [T83](tasks/T83-community-governance.md), [T85](tasks/T85-event-ranking.md), [T88](tasks/T88-organizer-tools.md), [T89](tasks/T89-memory-card.md).
- **Decisión sobre la app nativa** (D-080.6, T43, T44).
- **Patrocinio (Fase C):** T34, T91–T93, cuando haya una marca.
- **Infraestructura:** T45c, T48 si el uso lo pide.

### Orden unificado: cierre de Q1 + Fases 0, A, B y C (guía del 2026-12-02)

> **Sustituido en el orden por «Lanzamiento» (D-080).** Se conserva por las dependencias y las notas de cada tarea.

> **Referencia:** [`GUIA-2026-12-02-producto.md`](GUIA-2026-12-02-producto.md), D-058 a D-074. Auditoría: [`AUDITORIA.md`](AUDITORIA.md). Métricas: [`METRICAS.md`](METRICAS.md).
> **Este orden manda sobre la tabla «Fase Q1» de abajo** en lo que choquen (D-074). Máximo **2–3 PRs abiertas** antes de abrir otra (D-058.5), salvo excepción de Yago.
> Cada ficha lleva **Fase**, **Área**, **Prioridad** y **Tipo** en su cabecera (D-058.2). Política de privacidad: cada tarea redacta su texto; `TERMS_VERSION` se sube agrupado (D-074.7).

#### 0. Ya, sin código
| # | Tarea | Notas |
|---|---|---|
| T74a | [Cuenta de la asociación y quedada semanal fija en Vigo](tasks/T74-launch-setup.md) | Operativa (Yago y la dirección). Asistencia fuera de la app hasta T79 |

#### 1. En vuelo
#445 T90 (asistidas, sin enlace en el perfil) · PR `docs/` de D-079 (perfil desplazable, T97).

#### 2. Cierre de Q1 y Fase 0
| # | Tarea | Depende de | Paralelizable con | Notas |
|---|---|---|---|---|
| 1 | [T72 «Solo amigas»](tasks/T72-followers-only-events.md) | T61 (hecha) | T79a | `security-reviewer`; D-059 |
| 2 | [T73 Quién organiza](tasks/T73-who-organizes-picker.md) | T72 | T75 | — |
| 3 | [T79a Asistencia (backend)](tasks/T79-attendance-confirmation.md) | — | T72, T75 | `security-reviewer`. **Desde que está en producción cuenta la puerta A** |
| 3 | [T75 Renombrar sin perder el sello y aviso de capitana](tasks/T75-official-badge.md) | — | T79a | D-077 (sustituye a D-060) |
| 4 | [T79b Asistencia (front)](tasks/T79-attendance-confirmation.md) | T79a | T60a | — |
| 4 | [T79c «¿Fuiste?» en Inicio](tasks/T79-attendance-confirmation.md) | T79b (hecha) | T60b | Endpoint de pendientes + tarjeta compacta |
| 5 | [T60a/b Enlace público](tasks/T60-public-event-link.md) | T58b (hecha) | T79b | `security-reviewer` en T60a; sin `PRIVATE` (D-074.2). T60c: **OK de Yago a la spec** (D-012) |
| 6 | [T64a Formulario guiado](tasks/T64-guided-event-creation.md) → T64b Duplicar | T73, T57c, T58b, T63 | T65c | Empujón de ritmo (D-068); sin recurrencia |
| 7 | [T65c Chat de comunidad archivado](tasks/T65-community-page-and-wall.md) → [T66 Fusión](tasks/T66-merge-communities.md) | — / T65c | T64 | `security-reviewer`; la fusión de Vigo la ejecuta Yago |
| 8 | [T76 Coordinadoras](tasks/T76-coordinators-panel.md) · [T77 ✓ de la cuenta de la asociación](tasks/T77-official-account-badge.md) | T75 | entre sí | `security-reviewer`; revisadas con D-077 (verificada, sin «Oficial») |
| 9 | [T74b Sello, coordinadoras y fusión](tasks/T74-launch-setup.md) | T66, T75, T76 | — | Operativa (Yago) |

#### 3. Fase A — Base del ciclo y orden
| # | Tarea | Depende de | Paralelizable con | Notas |
|---|---|---|---|---|
| 10 | [T69a Eventos de producto](tasks/T69-product-analytics.md) → T69c Métricas (absorbe T81) | T57b, T62a / T69a, T79a, T76 | T86 | `security-reviewer`; T69b (privacidad) cuando toque |
| 11 | [T86 Primeros pasos y estados vacíos](tasks/T86-first-steps-empty-states.md) (absorbe T70b) | T59b (hecha) | T69 | D-069 |
| 12 | [T59c «Mañana» en Quedadas y «En curso» (sin tarjetas en el feed, D-082)](tasks/T59-home-upcoming-and-feed-cards.md) | T59a (hecha) | T78 | Absorbe la parte de Inicio de T90 |
| 13 | [T78 Límite de abiertas y aviso de duplicado](tasks/T78-open-events-limit.md) | T75 | T59c | D-062 |
| 14 | [T80a/b/c Series](tasks/T80-recurring-events.md) | T79, T64a | T90 | D-065; botón en la ficha en iPhone |
| 15 | [T90 Perfil: quedadas asistidas (API y pantallas)](tasks/T90-home-this-week.md) | T79 | T80 | `security-reviewer`; D-072.2–3. Seguidoras públicas y sin enlace en el perfil (D-079): lo enlaza T97 |
| 16 | [T65a/b Ficha de comunidad y muro](tasks/T65-community-page-and-wall.md) | T75, T58b | T67 | `security-reviewer` en T65b; zona cuando exista T82 |
| 17 | [T67 Mensajes](tasks/T67-messages-inbox-filter.md) · [T68 Denunciar](tasks/T68-report-everywhere.md) · [T70 a/c/d Diseño](tasks/T70-design-system-rollout.md) | T65c / T62b / pantallas | entre sí | — |

**Puerta A** (métrica de seguimiento desde D-080): una quedada semanal fija en Vigo, 4 semanas seguidas, ≥ 3 asistentes **confirmadas**, contando desde T79 en producción (D-074.5). Al cumplirla: decisión sobre React Native (D-074.6) y prueba UX-24 con 3–5 usuarias.

#### 4. Fase B — Activación, descubrimiento y captación
| # | Tarea | Depende de | Paralelizable con | Notas |
|---|---|---|---|---|
| 18 | [T82 Zonas de comunidad](tasks/T82-community-zones.md) → [T83 Requisito y archivado](tasks/T83-community-governance.md) | — / T82, T79 | T84 | Yago revisa la asignación de zonas |
| 19 | [T84 Etiquetas y filtros](tasks/T84-event-tags-filters.md) → [T85 Recomendación](tasks/T85-event-ranking.md) | T64a / T75, T79, T84 | T82 | Filtros en la búsqueda (D-074.3) |
| 20 | [T87 Primera quedada sin miedo](tasks/T87-first-event-without-fear.md) | T79, T62b | T89 | D-067 |
| 21 | [T89 Tarjeta de recuerdo](tasks/T89-memory-card.md) | T79, T60 | T87 | — |
| 22 | [T88 Herramientas para organizadoras](tasks/T88-organizer-tools.md) | T79, T64b | T89 | `security-reviewer` |
| 23 | [T97 Perfil desplazable por secciones](tasks/T97-scrollable-profile.md) | T90 | T88, T89 | D-079. Maqueta antes de programar. Después de lo que mueve la activación: el perfil no la empuja directamente |
| 23b | [T101 Primeros pasos: foto y presentación](tasks/T101-profile-starter-goals.md) | T86a, T97 | T88, T89 | D-069, D-053. Mismo endpoint y tarjeta, «n de N» sin gamificación. Apoya la puerta B (la quedada sigue siendo el paso que cuenta) |

**Puerta B** (métrica de seguimiento desde D-080): activación a 7 días ≥ 50 %. Despliegue completo al cumplirla; revisión obligatoria el **2027-03-31** si no (D-058.4).

#### 5. Fase C — Primer patrocinador
| # | Tarea | Depende de | Paralelizable con | Notas |
|---|---|---|---|---|
| 24 | [T34 Textos legales de publicidad](tasks/T34-monetization-legal.md) | — | T91 (backend) | Revisión jurídica antes de la primera campaña |
| 25 | [T91 Quedada patrocinada y ficha de marca](tasks/T91-sponsored-event.md) | T79, T34, T69a | — | D-073.1 |
| 26 | [T92 Límite de pagado](tasks/T92-paid-content-cap.md) ‖ [T93 Informe para marcas](tasks/T93-brand-report.md) | T91, T85 / T91, T69c | entre sí | D-073.3 en T93 |

**Puerta C:** un patrocinador local cerrado y un informe enviado.

#### Fuera de este orden
- **Infra y operación** (sin cambios): T07c, T26d, T27, T28, T48, T45c (opcional).
- **Sin fecha:** T23d, T41. **En pausa:** T43, T44 (D-051, se decide en la puerta A).
- **Fases anteriores** (Paso 0 a «Descubrimiento y confianza», rondas de pulido): en [`ROADMAP-HISTORICO.md`](ROADMAP-HISTORICO.md). De ahí sigue abierta además T36 (caché de datos compartida, en curso).
- **Cerradas o absorbidas en esta revisión** (D-074.1): T07 → T07c, T29, T32 (T32d descartada), T38, T81 → T69c, T70b → T86.
- **Después del despliegue completo (sin fichas 🔍):** P6, P7 (D-071.1), P8 (D-071.2), P9 (D-071.3), M2, M3 (D-073.2), M6 completo, M7, «Con aprobación» por quedada (D-059), Q2–Q5 del brief. Revisión de las reglas (T9) a los 3 meses, con datos.

### UI de la auditoría 2026-12-17

> Origen: [`ui-audit/README.md`](ui-audit/README.md). Los bugs pesan más que el pulido: **cola de bugs primero** (BUG-203 y BUG-204, con su ficha en `bugs/`), luego esta lista. Son PRs pequeñas e independientes, intercaladas con la fase en curso; ninguna bloquea el lanzamiento (D-080) salvo T103 y T105, que tocan lo primero que ve una usuaria nueva.

**Orden** (el del README): T102 (Inicio) → T103/T104 (crear quedada) → T105/T106 (acceso) → T107 (publicar) → T108 (mensajes) y T110 (lista de quedadas) → el resto de «gusto» (T111–T121).

**Decisiones de Yago (2026-12-17):** T102, T104 y T120 firmes (T102 y T104 con la alternativa; T120 se rehace la tarjeta); T109 descartada (no hacer nada en la bandeja); T110 firme, con la propuesta Q-2 a valorar en la PR (la búsqueda de quedadas se queda; si no le gusta, la cierra). **Solo T106 espera OK** en A-3 (cookies) y A-4 (consentimiento); la confirmación de contraseña **se queda**: se pide dos veces al crear la cuenta.

| Tarea | Título | Tamaño | Depende de | Nota |
|---|---|---|---|---|
| T102 | [Inicio: la quedada al principio](tasks/T102-home-upcoming-first.md) | M | T59b (hecha), T59c | firme (alternativa) |
| T103 | [Crear quedada: paso 1 más ligero, con la foto primero](tasks/T103-event-create-step1.md) | M | T57c, PR 430/434 (formularios guiados) | — |
| T104 | [Crear quedada: paso 3 con valores por defecto razonables](tasks/T104-event-create-step3-defaults.md) | M | T103 | firme (alternativa) |
| T105 | [Acceso y registro: textos en frase, sin placeholders engañosos](tasks/T105-access-polish.md) | S | — | — |
| T106 | [Acceso: banner de cookies y checkbox legal](tasks/T106-access-proposals.md) | S | T105 | espera OK de Yago (A-3, A-4) |
| T107 | [Publicar: foto primero y «Publicar en» al final](tasks/T107-post-photo-first.md) | S | — | — |
| T108 | [Mensajes: nombre completo en los DM y subtítulo del chat de quedada](tasks/T108-messages-names-header.md) | S | — | — |
| T110 | [Quedadas: la lista por delante del calendario](tasks/T110-events-list-first.md) | M | T51b (hecha) | firme; Q-2 a valorar en la PR |
| T111 | [Quedadas: mapa encuadrado en las quedadas visibles](tasks/T111-events-map-framing.md) | S | — | — |
| T112 | [Ficha de quedada: datos en una fila, «Quién va» antes que el mapa](tasks/T112-event-detail-polish.md) | M | T62b (hecha) | — |
| T113 | [Botones de fila secundarios y con verbo claro (Seguir, Unirse)](tasks/T113-row-buttons-secondary.md) | S | — | — |
| T114 | [Comunidades: contador claro, fichas ajenas y «Crear quedada» para capitanas](tasks/T114-communities-polish.md) | S | — | — |
| T115 | [Buscar: explorar vacío con salida y pestañas que no se cortan](tasks/T115-search-polish.md) | S | T113 | — |
| T116 | [Perfil: tarjetas de «Organizas» sin truncar y «Editar perfil» compacto](tasks/T116-profile-polish.md) | S | T97 (hecha) | — |
| T117 | [Notificaciones: sin campana amarilla y solo «Nuevas» / «Anteriores»](tasks/T117-notifications-polish.md) | S | — | — |
| T118 | [Ajustes: «Legal y normas» en una fila y verificar email como aviso](tasks/T118-settings-polish.md) | S | — | — |
| T119 | [Exponer el rol de personal en /api/users/me y quitar el sondeo de moderación](tasks/T119-role-in-me.md) | S | — | — |
| T120 | [Inicio: rehacer la tarjeta «¿Fuiste a …?»](tasks/T120-home-attended-card.md) | S | T79 (hecha) | firme |
| T121 | [Admin: usuaria de personal en el seed y auditoría visual](tasks/T121-admin-seed-audit.md) | S | — | — |

Dependencias entre ellas: T103 → T104; T105 → T106; T113 → T115. El resto se puede hacer en paralelo (T113 toca `shared/ui`: no a la vez que otras PR que cambien filas de usuarias). Q-2 de la auditoría (control «Lista · Mapa» sin lupa) va como propuesta a valorar dentro de T110, manteniendo la búsqueda de quedadas.

### Bugs sueltos (no cubiertos por ninguna tarea)

Se arreglan en PRs `fix/BUG-xxx-*` independientes, intercaladas según severidad (ver `WORKFLOW.md` §8):
BUG-006, BUG-007, BUG-031, BUG-038, BUG-94, BUG-96, BUG-97, BUG-98, BUG-99, BUG-105, BUG-106, BUG-147, BUG-148.

**Ronda 2026-10-28**: T20e (rol de autora en mensajes), T31b ([backend perfil ajeno e Inicio](tasks/T31b-profile-and-home-backend.md), D-023), T31c + T29i ([pestaña Comunidades](tasks/T29i-communities-tab.md)).
