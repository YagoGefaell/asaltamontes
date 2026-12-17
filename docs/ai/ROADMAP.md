# Roadmap — orden de implementación

> Prioridades de producto acordadas (2026-10-21): **Chat → Quedadas/eventos → Comunidades**. **Desde el 2026-11-30 manda el brief de quedadas** (D-052): ver «Fase Q1». **Desde el 2026-12-02, la guía de producto** (D-058) añade el **orden unificado** (cierre de Q1 + Fases 0, A, B y C, D-074), que manda sobre la tabla «Fase Q1». **Desde el 2026-12-10 manda el lanzamiento (D-080):** fase cerrada en producción hacia el 21 de febrero de 2027 y apertura pública el 8 de marzo. Ver «Lanzamiento».
> Entorno objetivo actual: **servidor privado de Yago** (docker compose). El hosting gestionado se planificará después de la demo.
> El estado de cada tarea está en su archivo (`tasks/Txx-*.md`); este documento solo define **orden y dependencias**.

## Cómo leer esto

- Las tareas se ejecutan **en el orden de la tabla** salvo que las dependencias permitan paralelizar.
- "Paralelizable con" indica qué puede ir en PRs simultáneas sin pisarse.
- Las tareas marcadas con 🔍 tienen spec de alto nivel: **el primer paso es refinarla** (completar alcance, archivos y criterios) y esa spec refinada va en la propia PR, o en una PR `docs/` previa si cambia el alcance.

## Fase Q1 — La quedada en el centro (brief del 2026-11-30, prioridad actual)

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

## Lanzamiento: fase cerrada hacia el 21 de febrero y apertura el 8 de marzo de 2027 (D-080)

> **Manda sobre el orden unificado de abajo.** Prioridad: una app bien hecha para las usuarias, en uso real por corredoras de confianza antes del anuncio del 8M. El patrocinio va después.
> **Congelación hacia el 8 de febrero:** después solo hay arreglos, pruebas y preparación. Si no da tiempo, se recorta **desde el final del bloque 1**, nunca del bloque 2.
> Las puertas A y B se siguen como métricas, no como condición (D-080.5). Límite WIP de siempre (2–3 PRs abiertas).

### 1. Producto para la fase cerrada (hasta ~8 feb), en este orden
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

### 2. Producción lista (en paralelo, antes del ~21 feb; casi todo lo ejecuta Yago)
| Tarea | Qué falta |
|---|---|
| [T28 Pruebas de carga](tasks/T28-load-testing.md) | Ejecutarla contra el VPS, informe y ajustes. **Antes del reinicio** de T99 |
| [T27 Observabilidad](tasks/T27-observability.md) | `SENTRY_DSN` en el VPS y monitor externo (T27d) |
| [T26d PWA en móviles reales](tasks/T26-pwa.md) | Prueba en iPhone y Android contra el VPS |
| [T07c4](tasks/T07c-public-vps.md) | Checklist de salida de `PRODUCTION_SETUP.md` |
| [T69b Política de privacidad](tasks/T69-product-analytics.md) | Texto (lo valida Yago) y `TERMS_VERSION` en el despliegue del lanzamiento (D-074.7) |
| [T99 Puesta en marcha](tasks/T99-launch-runbook.md) | Reinicio de datos, comunidades de zona y códigos (incluye [T74](tasks/T74-launch-setup.md)) y la apertura del 8M |

### 3. Durante la fase cerrada (21 feb – 8 mar)
Arreglos de lo que encuentren las coordinadoras, primero. Si hay hueco, en este orden:
1. [T76 Coordinadoras](tasks/T76-coordinators-panel.md): que la administración pueda cambiar o retirar capitanas en las comunidades verificadas (D-061.2). `security-reviewer`.
2. ~~[T60c Registro desde el enlace](tasks/T60-public-event-link.md)~~ **hecha**: ya lo cubría `keepReturnTo` (T60b); solo tests (D-080.8).
3. [T69c Métricas](tasks/T69-product-analytics.md): medir la apertura.
4. [T67 Mensajes «Quedadas · Privados»](tasks/T67-messages-inbox-filter.md).
5. [T84 Etiquetas y filtros](tasks/T84-event-tags-filters.md).

### 4. Después del 8M
- **Producto:** [T83](tasks/T83-community-governance.md), [T85](tasks/T85-event-ranking.md), [T88](tasks/T88-organizer-tools.md), [T89](tasks/T89-memory-card.md).
- **Decisión sobre la app nativa** (D-080.6, T43, T44).
- **Patrocinio (Fase C):** T34, T91–T93, cuando haya una marca.
- **Infraestructura:** T45c, T48 si el uso lo pide.

## Orden unificado: cierre de Q1 + Fases 0, A, B y C (guía del 2026-12-02)

> **Sustituido en el orden por «Lanzamiento» (D-080).** Se conserva por las dependencias y las notas de cada tarea.

> **Referencia:** [`GUIA-2026-12-02-producto.md`](GUIA-2026-12-02-producto.md), D-058 a D-074. Auditoría: [`AUDITORIA.md`](AUDITORIA.md). Métricas: [`METRICAS.md`](METRICAS.md).
> **Este orden manda sobre la tabla «Fase Q1» de abajo** en lo que choquen (D-074). Máximo **2–3 PRs abiertas** antes de abrir otra (D-058.5), salvo excepción de Yago.
> Cada ficha lleva **Fase**, **Área**, **Prioridad** y **Tipo** en su cabecera (D-058.2). Política de privacidad: cada tarea redacta su texto; `TERMS_VERSION` se sube agrupado (D-074.7).

### 0. Ya, sin código
| # | Tarea | Notas |
|---|---|---|
| T74a | [Cuenta de la asociación y quedada semanal fija en Vigo](tasks/T74-launch-setup.md) | Operativa (Yago y la dirección). Asistencia fuera de la app hasta T79 |

### 1. En vuelo
#445 T90 (asistidas, sin enlace en el perfil) · PR `docs/` de D-079 (perfil desplazable, T97).

### 2. Cierre de Q1 y Fase 0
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

### 3. Fase A — Base del ciclo y orden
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

### 4. Fase B — Activación, descubrimiento y captación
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

### 5. Fase C — Primer patrocinador
| # | Tarea | Depende de | Paralelizable con | Notas |
|---|---|---|---|---|
| 24 | [T34 Textos legales de publicidad](tasks/T34-monetization-legal.md) | — | T91 (backend) | Revisión jurídica antes de la primera campaña |
| 25 | [T91 Quedada patrocinada y ficha de marca](tasks/T91-sponsored-event.md) | T79, T34, T69a | — | D-073.1 |
| 26 | [T92 Límite de pagado](tasks/T92-paid-content-cap.md) ‖ [T93 Informe para marcas](tasks/T93-brand-report.md) | T91, T85 / T91, T69c | entre sí | D-073.3 en T93 |

**Puerta C:** un patrocinador local cerrado y un informe enviado.

### Fuera de este orden
- **Infra y operación** (sin cambios): T07c, T26d, T27, T28, T48, T45c (opcional).
- **Sin fecha:** T23d, T41. **En pausa:** T43, T44 (D-051, se decide en la puerta A).
- **Fases anteriores** (Paso 0 a «Descubrimiento y confianza», rondas de pulido): en [`ROADMAP-HISTORICO.md`](ROADMAP-HISTORICO.md). De ahí sigue abierta además T36 (caché de datos compartida, en curso).
- **Cerradas o absorbidas en esta revisión** (D-074.1): T07 → T07c, T29, T32 (T32d descartada), T38, T81 → T69c, T70b → T86.
- **Después del despliegue completo (sin fichas 🔍):** P6, P7 (D-071.1), P8 (D-071.2), P9 (D-071.3), M2, M3 (D-073.2), M6 completo, M7, «Con aprobación» por quedada (D-059), Q2–Q5 del brief. Revisión de las reglas (T9) a los 3 meses, con datos.

## UI de la auditoría 2026-12-17

> Origen: [`ui-audit/README.md`](ui-audit/README.md). Los bugs pesan más que el pulido: **cola de bugs primero** (BUG-203 y BUG-204, con su ficha en `bugs/`), luego esta lista. Son PRs pequeñas e independientes, intercaladas con la fase en curso; ninguna bloquea el lanzamiento (D-080) salvo T103 y T105, que tocan lo primero que ve una usuaria nueva.

**Orden** (el del README): T102 (Inicio) → T103/T104 (crear quedada) → T105/T106 (acceso) → T107 (publicar) → T108/T109 (mensajes) y T110 (lista de quedadas) → el resto de «gusto» (T111–T121).

**Esperan OK de Yago** (fichas con «Estado: propuesta»; chocan con decisiones o tareas descartadas, no se programan hasta responder):
- **T102** (I-1): choca con D-082 y D-053.2/D-069; alternativa: la franja ya existente pasa a ir la primera.
- **T104** (Q-5): quitar obligatorios cambia la promesa «sin miedo» (D-067, T57b); alternativa: preseleccionados y editables.
- **T106** (A-2/A-3/A-4): quita un campo de registro, cambia la barra de cookies (excepción de T29u) y acorta el consentimiento legal.
- **T109** (M-1): diferenciar tipos en la bandeja roza T67 (descartada); alternativa: no hacer nada.
- **T120** (I-3): quitar o rehacer la tarjeta «¿Fuiste a …?».

| Tarea | Título | Tamaño | Depende de | Nota |
|---|---|---|---|---|
| T102 | [Inicio: la quedada al principio](tasks/T102-home-upcoming-first.md) | M | T59b (hecha), T59c | espera OK de Yago |
| T103 | [Crear quedada: paso 1 más ligero, con la foto primero](tasks/T103-event-create-step1.md) | M | T57c, PR 430/434 (formularios guiados) | — |
| T104 | [Crear quedada: paso 3 con valores por defecto razonables](tasks/T104-event-create-step3-defaults.md) | M | T103 | espera OK de Yago |
| T105 | [Acceso y registro: textos en frase, sin placeholders engañosos](tasks/T105-access-polish.md) | S | — | — |
| T106 | [Acceso: confirmar contraseña, banner de cookies y checkbox legal](tasks/T106-access-proposals.md) | S | T105 | espera OK de Yago |
| T107 | [Publicar: foto primero y «Publicar en» al final](tasks/T107-post-photo-first.md) | S | — | — |
| T108 | [Mensajes: nombre completo en los DM y subtítulo del chat de quedada](tasks/T108-messages-names-header.md) | S | — | — |
| T109 | [Mensajes: distinguir el chat de quedada en la lista](tasks/T109-messages-chat-type-hint.md) | S | T108 | espera OK de Yago |
| T110 | [Quedadas: la lista por delante del calendario](tasks/T110-events-list-first.md) | M | T51b (hecha) | — |
| T111 | [Quedadas: mapa encuadrado en las quedadas visibles](tasks/T111-events-map-framing.md) | S | — | — |
| T112 | [Ficha de quedada: datos en una fila, «Quién va» antes que el mapa](tasks/T112-event-detail-polish.md) | M | T62b (hecha) | — |
| T113 | [Botones de fila secundarios y con verbo claro (Seguir, Unirse)](tasks/T113-row-buttons-secondary.md) | S | — | — |
| T114 | [Comunidades: contador claro, fichas ajenas y «Crear quedada» para capitanas](tasks/T114-communities-polish.md) | S | — | — |
| T115 | [Buscar: explorar vacío con salida y pestañas que no se cortan](tasks/T115-search-polish.md) | S | T113 | — |
| T116 | [Perfil: tarjetas de «Organizas» sin truncar y «Editar perfil» compacto](tasks/T116-profile-polish.md) | S | T97 (hecha) | — |
| T117 | [Notificaciones: sin campana amarilla y solo «Nuevas» / «Anteriores»](tasks/T117-notifications-polish.md) | S | — | — |
| T118 | [Ajustes: «Legal y normas» en una fila y verificar email como aviso](tasks/T118-settings-polish.md) | S | — | — |
| T119 | [Exponer el rol de personal en /api/users/me y quitar el sondeo de moderación](tasks/T119-role-in-me.md) | S | — | — |
| T120 | [Inicio: tarjeta «¿Fuiste a …?» legible (o fuera si la notificación ya lo cubre)](tasks/T120-home-attended-card.md) | S | T79 (hecha) | espera OK de Yago |
| T121 | [Admin: usuaria de personal en el seed y auditoría visual](tasks/T121-admin-seed-audit.md) | S | — | — |

Dependencias entre ellas: T103 → T104; T105 → T106; T108 → T109; T113 → T115. El resto se puede hacer en paralelo (T113 toca `shared/ui`: no a la vez que otras PR que cambien filas de usuarias). Q-2 de la auditoría (control «Lista · Mapa» sin lupa) está recogida como pregunta en T110, no como tarea.

## Bugs sueltos (no cubiertos por ninguna tarea)

Se arreglan en PRs `fix/BUG-xxx-*` independientes, intercaladas según severidad (ver `WORKFLOW.md` §8):
BUG-006, BUG-007, BUG-031, BUG-038, BUG-94, BUG-96, BUG-97, BUG-98, BUG-99, BUG-105, BUG-106, BUG-147, BUG-148.

**Ronda 2026-10-28**: T20e (rol de autora en mensajes), T31b ([backend perfil ajeno e Inicio](tasks/T31b-profile-and-home-backend.md), D-023), T31c + T29i ([pestaña Comunidades](tasks/T29i-communities-tab.md)).
