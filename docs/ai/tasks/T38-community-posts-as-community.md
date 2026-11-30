# T38 — Publicaciones de comunidad firmadas por la comunidad

- **Estado:** **Se reformula (D-052.7, 2026-11-30)**: Muro de comunidad con avisos solo de capitanas, firmados por la comunidad (T65b). Antes: pendiente (spec de Yago 2026-11-04)
- **Fase:** pulido de la demo
- **Depende de:** —
- **Rama sugerida:** `feat/T38a-community-post-author` (backend), `feat/T38b-community-post-card`
- **Cierra bugs:** —
- **Tamaño:** M → 3 PRs (T38a backend, T38b tarjeta, T38c publicaciones que sobreviven al borrado de la autora)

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

## Añadido tras la revisión de seguridad de T38a (Yago, 2026-11-05)
- **Bloqueos:** un bloqueo no oculta las publicaciones de comunidad, ni al leerlas ni al interactuar con ellas. Va en T38a.
- **T38c, borrado de cuenta** ✅ (hecha: sin migración, porque la purga deja la fila de `users` como cuenta anónima y la publicación apunta a ella; sus fotos no se borran; la consulta solo oculta durante el plazo de gracia las publicaciones de perfil): las publicaciones de comunidad de una usuaria que borra la cuenta se quedan, sin autora (migración: `posts.author_id` nullable o una cuenta «fantasma»; la consulta ya no puede exigir el `JOIN` con la autora en esas publicaciones). Las de perfil se siguen borrando. Tests: la purga deja la publicación de comunidad y el muro no cambia al pedir el borrado.
- **Orden de merge:** T38b (el frontend acepta `author: null`) antes que T38a. Si no, el feed se rompe al desplegar.
