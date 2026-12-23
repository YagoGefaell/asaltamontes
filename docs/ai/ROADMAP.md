# Roadmap — lo que queda por hacer

> El estado de cada tarea está en su ficha (`tasks/Txx-*.md`) y el de cada bug en `bugs/`; este documento solo define **orden y dependencias**. Todo lo anterior (Fase Q1, orden de lanzamiento D-080, orden unificado, UI de la auditoría, fases viejas) está en [`ROADMAP-HISTORICO.md`](ROADMAP-HISTORICO.md), con sus dependencias y notas. Última revisión: 2026-12-17, contrastada con `origin/main`.

## Ahora

Contexto (D-080): hay margen de sobra. Fase cerrada en producción hacia el ~21 de febrero de 2027, apertura pública el 8 de marzo, **congelación hacia el ~8 de febrero** (después, solo arreglos, pruebas y preparación). Prioridad: una app bien hecha para las usuarias, antes que el patrocinio. Los datos de producción se borran antes del despliegue: los bugs que solo afectan a datos de hoy pesan poco.

**Reglas de lectura**
- Se ejecuta **en el orden de los bloques y de cada lista**; dentro de un bloque, de arriba abajo.
- **WIP: máx. 4 PRs abiertas.** Paralelizar solo tareas independientes (**máx. 2 agentes** a la vez).
- **T103 y T104 en serie** (tocan los mismos archivos). T105 antes que T103. T102 y T120 van **juntas** (las dos son Inicio).
- **T113 toca `shared/ui`**: va sola, no a la vez que PRs que cambien filas de usuarias. T115 después de T113.
- **Descartadas por Yago (2026-12-18), se saltan:** T102, T120, T110 y T112 (prefiere esas pantallas como estaban; motivo en cada ficha). Las demás fichas de la auditoría de UI no son vinculantes: cambios mínimos, sin reordenar pantallas.
- Una tarea hecha en su ficha (`Estado: hecho`) sale de aquí. Sin decisiones nuevas: lo no decidido se pregunta a Yago.

### 1. Bugs abiertos
1. [BUG-203](bugs/BUG-203-community-profile-redirects-to-previous-slug.md) (la ficha de comunidad redirige al slug anterior) y [BUG-204](bugs/BUG-204-event-chat-empty-state-says-at-title.md) (estado vacío del chat de quedada).
2. Push y sesión: [BUG-135](bugs/BUG-135-push-sender-resolved-by-mutable-username.md), [136](bugs/BUG-136-push-dispatch-device-cap-by-id.md), [137](bugs/BUG-137-dns-resolution-without-timeout-in-web-push.md), [138](bugs/BUG-138-staff-session-treated-as-person-when-me-fails.md), [139](bugs/BUG-139-blank-screen-while-me-is-loading.md), [140](bugs/BUG-140-auth-guard-loses-destination.md).
3. Resto, por gravedad: [BUG-165](bugs/BUG-165-unread-and-push-skip-blocked-side.md), [BUG-081](bugs/BUG-081-intermittent-500-on-first-profile-post.md) (no reproducible), [BUG-084](bugs/BUG-084-verification-email-abuse-and-token-logging.md) (solo quedan captcha y `VerifiedGuard`: esperan decisión de producto).

Aplazado por Yago, no implementar: BUG-86 (borrar cuenta evade sanciones).

### 2. Primera impresión
Orden: T105 → T103 → T104 → T107 → T102 + T120.
| # | Tarea | Depende de | Notas |
|---|---|---|---|
| 1 | [T105 Acceso y registro: textos en frase](tasks/T105-access-polish.md) | — | S |
| 2 | [T103 Crear quedada: paso 1 más ligero, foto primero](tasks/T103-event-create-step1.md) | — | M. En serie con T104 |
| 3 | [T104 Crear quedada: paso 3 con valores por defecto](tasks/T104-event-create-step3-defaults.md) | T103 | M. Firme (con la alternativa) |
| 4 | [T107 Publicar: foto primero y «Publicar en» al final](tasks/T107-post-photo-first.md) | — | S |
| 5 | [T102 Inicio: la quedada al principio](tasks/T102-home-upcoming-first.md) + [T120 tarjeta «¿Fuiste a …?»](tasks/T120-home-attended-card.md) | T59c, T79 (hechas) | M + S, juntas. Firmes (T102 con la alternativa; T120 rehace la tarjeta) |

### 3. Quedadas
| # | Tarea | Notas |
|---|---|---|
| 6 | [T110 Quedadas: la lista por delante del calendario](tasks/T110-events-list-first.md) | M. Firme. La búsqueda de quedadas se queda; Q-2 (control «Lista · Mapa» sin lupa) va como propuesta a valorar en la PR: si no le gusta, Yago la cierra |
| 7 | [T111 Mapa encuadrado en las quedadas visibles](tasks/T111-events-map-framing.md) | S |
| 8 | [T112 Ficha de quedada: datos en una fila, «Quién va» antes que el mapa](tasks/T112-event-detail-polish.md) | M |

### 4. Pulido transversal
Orden: T113 → T115; el resto en cualquier orden (T114, T116, T117, T118, T108).
| # | Tarea | Depende de | Notas |
|---|---|---|---|
| 9 | [T113 Botones de fila secundarios y con verbo claro](tasks/T113-row-buttons-secondary.md) | — | S. **Sola** (toca `shared/ui`) |
| 10 | [T115 Buscar: explorar vacío con salida y pestañas](tasks/T115-search-polish.md) | T113 | S |
| 11 | [T114 Comunidades: contador, fichas ajenas, «Crear quedada» para capitanas](tasks/T114-communities-polish.md) | — | S |
| 12 | [T116 Perfil: «Organizas» sin truncar, «Editar perfil» compacto](tasks/T116-profile-polish.md) | — | S |
| 13 | [T117 Notificaciones: sin campana amarilla, «Nuevas» / «Anteriores»](tasks/T117-notifications-polish.md) | — | S |
| 14 | [T118 Ajustes: «Legal y normas» en una fila, verificar email como aviso](tasks/T118-settings-polish.md) | — | S |
| 15 | [T108 Mensajes: nombre completo en los DM y subtítulo del chat de quedada](tasks/T108-messages-names-header.md) | — | S |

### 5. Operativas y sin prisa
| # | Tarea | Notas |
|---|---|---|
| 16 | [T119 Rol de personal en `/api/users/me`, sin sondeo de moderación](tasks/T119-role-in-me.md) | S. Pasa `security-reviewer` |
| 17 | [T121 Admin: usuaria de personal en el seed y auditoría visual](tasks/T121-admin-seed-audit.md) | S |

### 6. Arreglos de interfaz aprobados (prioridad baja)
Aprobados por Yago sobre maquetas (2026-12-21). Van **detrás de los bloques 1–5**. Orden: T122 → … → T128 (T106, hecha). De una en una las que comparten archivos: T124, T127 y T128 (ficha), T126 y T128 (contenedores de pantalla).
| # | Tarea | Depende de | Notas |
|---|---|---|---|
| 19 | [T122 Quedada compartida: de quién es la página y qué ha fallado](tasks/T122-shared-event-page-states.md) | — | S. Lo que ve quien llega |
| 20 | [T123 Textos en español y en el tono de la app](tasks/T123-spanish-copy-fixes.md) | — | S. Pasa `security-reviewer` si toca el mensaje de acceso en el servidor |
| 21 | [T124 Ficha: título entero y fecha una sola vez](tasks/T124-event-detail-title-and-date.md) | — | M. Lo de cada semana. No reabre T112 |
| 22 | [T125 Crear y editar quedada: el botón siempre en el mismo sitio](tasks/T125-event-form-fixed-actions.md) | — | S |
| 23 | [T126 Pantallas cortas sin desplazamiento sobrante](tasks/T126-short-screens-extra-scroll.md) | — | S |
| 24 | [T127 Sin conexión: un aviso claro con «Reintentar»](tasks/T127-offline-notice.md) | T122 | M. Lo ocasional. Mejor con BUG-219 mergeado |
| 25 | [T128 Ordenador: la misma columna central](tasks/T128-desktop-central-column.md) | — | S. Después de T124–T126 |
| 26 | [T129 Cuenta privada: sus quedadas, «Seguidoras» por defecto](tasks/T129-private-account-followers-default.md) | — | S. Privacidad: va antes de T122 (Yago, 2026-12-22). Migración Flyway |
| 27 | [T130 Solicitudes de mensaje](tasks/T130-message-requests.md) | — | L: T130a backend → T130b frontend. D-083. `security-reviewer` en T130a |

### 7. Idiomas (pedido por Yago, 2026-12-22)
Después del bloque 6 (T124–T128 tocan los mismos textos). Preguntas abiertas en la ficha.
| # | Tarea | Depende de | Notas |
|---|---|---|---|
| 28 | [T131 Cambiar el idioma de la aplicación](tasks/T131-language-switch.md) | — | L: T131a base + Ajustes + migración → T131b resto de pantallas → T131c servidor (errores, push, correo; `security-reviewer` por el mensaje de acceso) |

## Después (lo operativo de Yago y lo diferido)

Por este orden, sin prisa hasta la preparación del lanzamiento (antes del ~21 feb):
1. [T74b](tasks/T74-launch-setup.md) Sello, coordinadoras y fusión de Vigo (operativa; T66, T75 y T76 están hechas).
2. [T99](tasks/T99-launch-runbook.md) Puesta en marcha: reinicio de datos, comunidades de zona y códigos (incluye T74) y la apertura del 8M. T28 (punto 3) va **antes del reinicio** de T99.
3. [T28](tasks/T28-load-testing.md), [T27](tasks/T27-observability.md) (`SENTRY_DSN` en el VPS y monitor externo), [T26d](tasks/T26-pwa.md) (PWA en iPhone y Android), [T07c](tasks/T07c-public-vps.md) (checklist de salida de `PRODUCTION_SETUP.md`), [T24e](tasks/T24e-google-reauth-propia.md) (prueba con una cuenta Google real en el VPS).
4. [T60](tasks/T60-public-event-link.md) imagen og generada · [T45c](tasks/T45-staff-admin-account.md) · [T23](tasks/T23-privacy-reports.md) (queda T23d2).
5. Abiertas sin fecha: [T70](tasks/T70-design-system-rollout.md) (repaso final de pantallas), [T69](tasks/T69-product-analytics.md) T69c-2 (cifras de coordinadoras), [T36](tasks/T36-data-cache.md) (caché de datos compartida, en curso).

**Después del 8M** (como estaba, D-080):
- **Producto:** [T83](tasks/T83-community-governance.md) (salvo T83a/b, descartadas), [T85](tasks/T85-event-ranking.md), [T88](tasks/T88-organizer-tools.md) (salvo T88a, descartada). (T89 ya está hecha.)
- **Decisión sobre la app nativa** (D-080.6, T43, T44; en pausa por D-051).
- **Patrocinio (Fase C):** [T34](tasks/T34-monetization-legal.md), [T91](tasks/T91-sponsored-event.md), [T92](tasks/T92-paid-content-cap.md), [T93](tasks/T93-brand-report.md), cuando haya una marca.
- **Infraestructura:** T45c, [T48](tasks/T48-horizontal-scaling-readiness.md) solo si el uso lo pide. Sin fecha: T23d, T41.
- Q2–Q5 del brief, P6–P9, M2, M3, M6 completo, M7 y «Con aprobación» por quedada: ver el histórico y la guía.

**Descartadas por Yago (no se proponen):** T67, T83a/b, T84b/c/d, T88a, T109.
