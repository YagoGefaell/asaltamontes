# Roadmap — orden de implementación

> Prioridades de producto acordadas (2026-10-21): **Chat → Quedadas/eventos → Comunidades**.
> Entorno objetivo actual: **servidor privado de Yago** (docker compose). El hosting gestionado se planificará después de la demo.
> El estado de cada tarea está en su archivo (`tasks/Txx-*.md`); este documento solo define **orden y dependencias**.

## Cómo leer esto

- Las tareas se ejecutan **en el orden de la tabla** salvo que las dependencias permitan paralelizar.
- "Paralelizable con" indica qué puede ir en PRs simultáneas sin pisarse.
- Las tareas marcadas con 🔍 tienen spec de alto nivel: **el primer paso es refinarla** (completar alcance, archivos y criterios) y esa spec refinada va en la propia PR, o en una PR `docs/` previa si cambia el alcance.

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
| T27 | [Observabilidad (Sentry, métricas, uptime)](tasks/T27-observability.md) (T27a–e; ninguna bloqueada por T07c) | T03 | T26 | — |
| T28 | 🔍 [Pruebas de carga con k6 y tuning](tasks/T28-load-testing.md) | T10, T15, T07 | — | — |

La demo sale en dos hitos (Yago, 2026-11-11). El VPS ya funciona y se despliega a mano (D-029, T07c1–c2); Resend, Google con la cuenta de la asociación y los textos legales (T25) están listos.

**🏁 Hito 1: Demo cerrada** (simplificada, D-039).
- **T07c4**: puesta en marcha (checklist de salida, privacidad con Hetzner como encargado).
- **T27d**: solo el monitor de UptimeRobot sobre `/actuator/health` (configuración de Yago, `PRODUCTION_SETUP.md` §12).
- **Despliegue** en el VPS de `main` con todo lo anterior (`scripts/deploy/deploy-public.sh`).
- **Checklist de salida de [`PRODUCTION_SETUP.md`](PRODUCTION_SETUP.md)** cumplido (lo marca Yago) y Yago da el OK.

**Hito 2: Demo ampliada**: antes de invitar a más gente.
- **T07c3**: copias externas cifradas (#318, en borrador) y latido nocturno a healthchecks.io (#319, en borrador). Se rebasan y se activan en el VPS.
- **T27b/T27c**: errores a Sentry (backend y frontend, sin PII).
- **T28**: pruebas de carga con k6 y tuning, ya con usuarias reales en el VPS. Hay que acordar dónde se lanzan: ventana con cuentas de prueba separadas o un entorno aparte, y no vaciar la BD.
- **T26d**: verificación de la PWA en móviles reales contra el VPS.

## App móvil nativa y beta (después de lanzar la demo, D-037)

La demo sale con la PWA. Desde entonces la PWA solo recibe arreglos, y el trabajo nuevo va a la app de React Native (Expo).

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T44 | 🔍 [Autenticación para clientes móviles](tasks/T44-mobile-auth.md) — **esperar el OK de Yago antes de programar** (D-012) | — | T42a–b | — |
| T42 | [Push: dispositivos y envío genérico](tasks/T42-web-push.md) (T42a–b backend primero; T42c, Web Push en la PWA, opcional; T42d ajustes) | T18 (T07c y T26 solo para T42c) | T44 | — |
| T43 | 🔍 [App móvil con React Native (Expo)](tasks/T43-mobile-app-expo.md) (fases: base y acceso → chat → notificaciones y push → testers → quedadas → comunidades y feed → resto → tiendas) | T44 (acceso), T42a–b (push) | T42c–d | — |

**Hito: app con las testers** = T43 hasta la fase de testers (acceso, chat, notificaciones con push) en TestFlight y en la prueba interna de Google Play.
**Hito: PWA congelada** = la app iguala a la PWA; la web se queda en lo mínimo (D-037 punto 5).

## Después de la demo (no planificado al detalle)

- Perfeccionar el pipeline (Yago, 2026-10-21): p. ej. imágenes construidas en CI y publicadas en GHCR, deploy por tag/imagen en lugar de build en el servidor, rollback automático si el healthcheck falla, smoke tests tras el deploy, escaneo de dependencias (Dependabot/OWASP). Hasta entonces, T07 solo hace las mejoras mínimas de `deploy.yml`.
- Redis: caché, rate limiting distribuido, relay de STOMP para varias instancias del backend.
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

## Descubrimiento y confianza (después de T22)

| # | Tarea | Depende de | Paralelizable con | Cierra bugs |
|---|---|---|---|---|
| T32 | 🔍 [Recomendaciones con puntuación (comunidades, quedadas, usuarias, publicaciones)](tasks/T32-recommendations.md) | T22, T23a, T13 (T29l descartada) | T33 | — |
| T33 | 🔍 [Comunidades verificadas](tasks/T33-verified-communities.md) | T23 (panel de moderación) | T32 | — |

Specs refinadas (2026-11-01), pendientes de las preguntas de Yago. Orden recomendado: T33a → T32a ∥ T32b → T33b → T32c → T32d (T32e solo si Yago decide dónde se ven las quedadas recomendadas).

## Bugs sueltos (no cubiertos por ninguna tarea)

Se arreglan en PRs `fix/BUG-xxx-*` independientes, intercaladas según severidad (ver `WORKFLOW.md` §8):
BUG-006, BUG-007, BUG-031, BUG-038, BUG-94, BUG-96, BUG-97, BUG-98, BUG-99, BUG-105, BUG-106.

**Ronda 2026-10-28**: T20e (rol de autora en mensajes), T31b ([backend perfil ajeno e Inicio](tasks/T31b-profile-and-home-backend.md), D-023), T31c + T29i ([pestaña Comunidades](tasks/T29i-communities-tab.md)).
