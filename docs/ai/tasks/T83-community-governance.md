# T83 — Requisito para crear comunidades, ocultar inactivas y archivar

- **Estado:** en curso (T83a hecho; T83b pendiente)
- **Fase:** B · **Área:** comunidades · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P12 · **Decisión:** D-064.1, D-064.4
- **Depende de:** T82; T79 para el requisito de asistencias
- **Rama sugerida:** dividir: `feat/T83a-community-create-rule`, `feat/T83b-community-inactivity`
- **Tamaño:** M (2 PRs)

## Alcance
### T83a — Requisito
- Crear comunidad exige **4 semanas de cuenta** y, cuando exista T79, **2 asistencias confirmadas** (`asaltamontes.communities.create.min-account-days`, `min-attended`). Exentas la administración y las cuentas oficiales (T77). Error con lo que falta («Podrás crear una comunidad dentro de 9 días»).
- El botón «Crear comunidad» explica el requisito en vez de esconderse.
- **Hecho (T83a):** `CommunityCreationRule` (comprobado en `POST /api/communities`, 403 con lo que falta) y `GET /api/communities/me/creation-rule` (`allowed`, `daysLeft`, `attendedMissing`, `reason`). Las asistencias cuentan como `attendedCount` del perfil (T90). Exentas: rol `ADMIN`, cuenta `STAFF` y cuentas verificadas (T77). `/communities/new` muestra lo que falta en lugar del formulario (con «Ver quedadas» si faltan asistencias). El seeder de desarrollo no pasa por el requisito.
### T83b — Inactividad
- `community_activity_stats` (V28) gana `last_event_at` y `last_post_at` (o se calculan en el job).
- Sin quedadas publicadas en **60 días**: fuera de recomendaciones y descubrimiento; sí en búsqueda y por enlace.
- **6 meses** sin quedadas ni publicaciones: notificación a la propietaria («Tu comunidad se archivará el …»); **30 días** después, `communities.archived_at`: solo lectura, fuera de la búsqueda, la propietaria la reactiva desde ajustes. **Nunca las oficiales.**
- Plazos en la configuración.

## Criterios de aceptación
- [ ] Una cuenta de menos de 4 semanas no crea comunidades y sabe cuándo podrá.
- [ ] Una comunidad sin quedadas en 60 días no se recomienda, pero se encuentra buscándola.
- [ ] El archivado avisa 30 días antes, no toca las oficiales y es reversible.

## Tests requeridos
- IT del requisito (con y sin T79), del job (fechas límite) y de reactivar. Componentes.
