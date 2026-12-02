# T76 — Coordinadoras: capitanas de comunidades oficiales gestionadas desde el panel

- **Estado:** pendiente
- **Fase:** A · **Área:** comunidades, seguridad · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P11 · **Decisión:** D-061
- **Depende de:** T75
- **Rama sugerida:** `feat/T76-coordinators-panel`
- **Tamaño:** M (`security-reviewer`: permisos y panel)

## Objetivo
Que la dirección de la asociación designe y retire a las coordinadoras de cada comunidad oficial, sin crear un rol nuevo.

## Contexto
- Roles `OWNER/MODERATOR/MEMBER` (`CommunityRole`); `CommunityModerationService` (ascender, degradar, transferir); `isCommunityStaff` en `EventService`.
- Panel: `/api/admin/**` con `hasRole('ADMIN')`; `admin_audit_log`; `AdminVerificationController`.

## Alcance
### Backend
- En el panel, para comunidades oficiales: ver capitanas; ascender a una miembro a MODERATOR; degradar a MEMBER; transferir la propiedad a la cuenta de la asociación o a una coordinadora (D-061.3). Todo con `admin_audit_log`.
- Transferir desde el panel no quita el sello (como el renombrado de T75); el resto de cambios de propietaria siguen quitándolo.
- En el panel, aviso de las comunidades oficiales cuya propietaria no es ni la cuenta de la asociación ni una coordinadora designada desde el panel.
- Los nombramientos de moderadora hechos por la propietaria quedan en el registro de moderación, visible en el panel.
### Frontend
- Pantalla del panel «Capitanas» en la ficha de comunidad oficial.
- En la ficha de una comunidad oficial, enlace «Cómo se designan las coordinadoras» al texto de la dirección (una página estática o un documento legal más, sin versión de aceptación).

## Fuera de alcance
- Métricas de la comunidad para las coordinadoras (T69c, que absorbe T81).

## Criterios de aceptación
- [ ] La administración asciende, degrada y transfiere en comunidades oficiales; cada acción queda auditada.
- [ ] Una usuaria sin rol ADMIN no puede usar esos endpoints (403).
- [ ] El panel señala las oficiales que no cumplen la regla de propietaria.

## Tests requeridos
- IT de cada acción con ADMIN, con STAFF y sin rol; auditoría; sello al transferir desde el panel. Componente de la pantalla.
