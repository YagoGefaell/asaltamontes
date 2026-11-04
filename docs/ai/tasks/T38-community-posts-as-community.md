# T38 — Publicaciones de comunidad firmadas por la comunidad

- **Estado:** pendiente (spec de Yago 2026-11-04)
- **Fase:** pulido de la demo
- **Depende de:** —
- **Rama sugerida:** `feat/T38a-community-post-author` (backend), `feat/T38b-community-post-card`
- **Cierra bugs:** —
- **Tamaño:** M → 2 PRs

## Objetivo
Una publicación hecha en una comunidad **la firma la comunidad**: se ve su foto, su nombre y el sello de verificada, no quién la escribió. La autora se sigue guardando (`posts.author_id`) para moderación. Decisión: **D-032**.

## Quién ve a la autora
- **Equipo de esa comunidad** (propietaria y moderadoras): una línea discreta «Publicado por @ana» bajo la cabecera de la tarjeta.
- **Moderación de la app** (ADMIN/MODERATOR): en el panel, al revisar una denuncia (ya hay copia en `reports`).
- **Nadie más**: la API **no envía** la autora a quien no sea del equipo (ni username ni foto ni id). No basta con ocultarla en el front.

## Alcance
### Backend (datos personales: pasar `security-reviewer`)
- `PostDto`: en publicaciones de comunidad, `author` es `null` salvo para el equipo de esa comunidad. `Community` gana `imageUrl`.
- Lo mismo en todo lo que exponga publicaciones o sus comentarios: feed, muro de comunidad, detalle y notificaciones. **Una notificación «X ha comentado tu publicación» le llega a la autora**, pero las notificaciones a terceros no revelan quién la escribió.
- Las publicaciones de comunidad **nunca salen en el perfil** de la autora (comprobar el muro de perfil).
- `canDelete` sigue igual: autora y equipo.

### Frontend
- `PostCard`: si hay `community`, la cabecera es la comunidad (avatar de la comunidad, nombre con `VerifiedBadge`, enlace a la comunidad) y debajo «hace 1 h». Si llega `author` (equipo), la línea «Publicado por @ana».
- Denunciar una publicación de comunidad sigue funcionando sin conocer a la autora.

## Criterios de aceptación
- [ ] Una miembro normal o una no miembro no reciben la autora en ningún endpoint (test de integración por endpoint).
- [ ] La propietaria y las moderadoras de esa comunidad sí la reciben; las de otra comunidad, no.
- [ ] La tarjeta muestra la comunidad como autora (test de componente).
