# T75 — «Oficial Asaltamontes»: fusión con la verificación y firma solo en oficiales

- **Estado:** pendiente
- **Fase:** 0 (reajuste) · **Área:** comunidades, quedadas · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P13 · **Decisión:** D-060 (modifica D-054 y T59d)
- **Depende de:** —
- **Rama sugerida:** `feat/T75-official-badge`
- **Tamaño:** M (una PR; `security-reviewer`: cambia quién puede firmar)

## Objetivo
Un único distintivo reconocible y que «Quedada de X ✓» solo lo lleven las comunidades que la asociación ha designado.

## Contexto
- Sello: `communities.verified_at` (V29), `CommunityVerificationService` (pedir, aprobar, `unverify`, `revokeIfVerified` al renombrar o cambiar de propietaria).
- Firma: `events.hosted_by_community` (V46). `EventService`: `create`, `canPublish`, `canEdit`, `announceToMembers` (V-3, solo firmadas).
- Front: `VerifiedBadge`, `CommunityName`, `EventCard` («Quedada de …»), `CommunityVerification` (ajustes), formulario (`hostedByCommunity`, T73).
- Según Yago, hoy no hay ninguna comunidad verificada: el impacto en datos es mínimo.

## Alcance
### Backend
- Crear y publicar firmada (`hostedByCommunity: true`) exige que la comunidad sea oficial (`verified_at` no nulo) y ser capitana. Si no, 400 con un mensaje claro.
- V-3: `announceToMembers` salta cuando publica una **capitana** en cualquier comunidad, esté firmada o no (D-060.5).
- Renombrar desde el panel de administración no llama a `revokeIfVerified` (D-060.6). El renombrado por la propietaria y el cambio de propietaria lo siguen quitando. Endpoint de renombrado en el panel si no existe, con `admin_audit_log`.
- Si se pierde el sello, las firmadas siguen igual; el DTO dice `communityVerified: false` y el front pinta sin ✓.
### BD
- Migración (`/new-migration`): las quedadas **futuras** con `hosted_by_community = true` en comunidades sin sello pasan a `false`, con notificación a la organizadora (patrón de V47). Las pasadas no se tocan.
### Frontend
- Textos: «Verificada» → «Oficial Asaltamontes» (distintivo, ajustes, panel, tooltip/aria-label).
- El selector de quién organiza (T73) solo ofrece «{comunidad} ✓» en comunidades oficiales.

## Fuera de alcance
- Distintivo de cuenta (T77). Roles desde el panel (T76).

## Criterios de aceptación
- [ ] Una capitana de una comunidad sin sello no puede firmar; en una oficial, sí.
- [ ] Publicar como capitana avisa a las miembros (V-3) en cualquier comunidad.
- [ ] Renombrar desde el panel conserva el sello; desde la propia comunidad, lo quita.
- [ ] La migración solo toca futuras firmadas en comunidades sin sello y avisa a su organizadora.
- [ ] En ningún sitio aparece ya «Verificada».

## Tests requeridos
- IT de crear/publicar firmada con y sin sello; V-3 según rol; renombrado desde el panel y desde la comunidad; migración (Testcontainers). Componentes del distintivo y del selector. `/ui-review`.
