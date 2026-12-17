# T76 — Coordinadoras: capitanas de comunidades verificadas gestionadas desde el panel

- **Estado:** hecho (PR feat/T76-coordinators-panel; revisada con D-077 el 2026-12-07)
- **Fase:** A · **Área:** comunidades, seguridad · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P11 · **Decisión:** D-061, leída con D-077 (donde D-061 dice «oficial», aquí es **verificada**: el sello es el ✓ de siempre)
- **Depende de:** T75 (hecha: renombrar desde el panel conserva el sello)
- **Rama sugerida:** `feat/T76-coordinators-panel`
- **Tamaño:** M (`security-reviewer`: permisos y panel)

## Objetivo
Que la dirección de la asociación designe y retire a las coordinadoras de cada comunidad verificada, sin crear un rol nuevo. Nada cambia en lo que ve una usuaria: no hay rótulo «Oficial» ni «Coordinadora» (D-077); las capitanas siguen siéndolo.

## Contexto
- Roles `OWNER/MODERATOR/MEMBER` (`CommunityRole`); `CommunityModerationService` (ascender, degradar, transferir); `isCommunityStaff` en `EventService`.
- Panel: `/api/admin/**` con `hasRole('ADMIN')`; `admin_audit_log`; `AdminVerificationController`.

## Alcance
### Backend
- En el panel, para comunidades verificadas: ver capitanas; ascender a una miembro a MODERATOR; degradar a MEMBER; transferir la propiedad a la cuenta de la asociación o a una coordinadora (D-061.3). Todo con `admin_audit_log`.
- Transferir desde el panel no quita el sello (como el renombrado desde el panel de T75); el resto de cambios de propietaria siguen quitándolo.
- En el panel, aviso de las comunidades verificadas cuya propietaria no es ni la cuenta de la asociación ni una coordinadora designada desde el panel.
- Los nombramientos de moderadora hechos por la propietaria quedan en el registro de moderación, visible en el panel.
### Frontend
- Pantalla del panel «Capitanas» en la ficha de comunidad verificada.
- En los ajustes de una comunidad verificada (no en su ficha: Yago, PR 510), enlace «Cómo se designan las coordinadoras» al texto de la dirección (una página estática o un documento legal más, sin versión de aceptación).

## Cómo quedó (2026-12-17)
- **Designada** = columna `community_members.designated_at` (V68; CHECK: solo OWNER/MODERATOR). La pone el panel al designar o al transferir; la borran degradar o expulsar (también la propietaria) y una fusión (la designación era de la absorbida).
- **Cuenta de la asociación** = `asaltamontes.coordinators.association-username` (por defecto `asaltamontesfemale`); solo cuenta si además tiene el ✓ de cuenta (T77), porque el username no está reservado.
- Endpoints (solo ADMIN): `GET/POST /api/admin/communities/{slug}/captains`, `DELETE …/captains/{username}`, `PUT …/owner`, `GET …/role-log`, `GET /api/admin/communities/owner-rule-warnings`. Auditoría: `COORDINATOR_DESIGNATED`, `COORDINATOR_REMOVED`, `COMMUNITY_OWNER_CHANGED`.
- Pantalla `/admin/communities/{slug}/captains` («Capitanas»), entrada desde Verificaciones (lista de verificadas que no cumplen la regla + campo para abrir cualquiera). En los ajustes de una verificada (grupo «Información»), enlace a `/legal/coordinadoras` (texto informativo sin versión, borrador hasta que lo escriba la dirección).

## Fuera de alcance
- Rótulos «Oficial» o «Coordinadora» en la app (D-077).
- Métricas de la comunidad para las coordinadoras (T69c, que absorbe T81).

## Criterios de aceptación
- [ ] La administración asciende, degrada y transfiere en comunidades verificadas; cada acción queda auditada.
- [ ] Una usuaria sin rol ADMIN no puede usar esos endpoints (403).
- [ ] El panel señala las verificadas que no cumplen la regla de propietaria.

## Tests requeridos
- IT de cada acción con ADMIN, con STAFF y sin rol; auditoría; sello al transferir desde el panel. Componente de la pantalla.
