# T50 — «Me gusta» en los comentarios de las publicaciones

- **Estado:** T50a (backend) y T50b (front) hechas, la notificación de «me gusta» la añade T55e (D-050). Sin doble toque: el corazón basta y el menú del comentario se abre con una pulsación larga
- **Fase:** Octava ronda (2026-11-18)
- **Depende de:** T22a2 (me gusta y comentarios en publicaciones, hecha)
- **Rama sugerida:** `feat/T50a-comment-likes-backend`, `feat/T50b-comment-likes-front`
- **Cierra bugs:** —
- **Tamaño:** S–M → 2 PRs

## Objetivo
Como en Instagram: cada comentario tiene un corazón pequeño a la derecha, con el número de «me gusta» debajo del texto si tiene alguno.

## Contexto (main a 2026-11-18)
- Publicaciones: `PostLike` y `PUT`/`DELETE /api/posts/{publicId}/like` (`PostController`).
- Comentarios: `PostComment` y `CommentDto(id, body, createdAt, author, canDelete)`, sin «me gusta».
- **Los «me gusta» de publicaciones no generan notificación** (`NotificationType` no tiene `POST_LIKED`). Ver la pregunta 1.
- Última migración en main: V42. Usa `/new-migration` y el siguiente número libre al implementar.

## T50a — Backend
- Tabla `post_comment_likes` (`comment_id` FK con `ON DELETE CASCADE`, `user_id` FK, `created_at`, PK compuesta `(comment_id, user_id)`). Índice por `comment_id` para el recuento.
- `PUT` / `DELETE /api/posts/{postPublicId}/comments/{commentPublicId}/like`. Son idempotentes, como las de la publicación.
- Mismas reglas de visibilidad que comentar o dar «me gusta» a la publicación:
  - Hay que poder ver la publicación (privacidad, comunidad privada, T23d).
  - Sin bloqueo en ninguna dirección con la autora del comentario (D-022).
  - Nada sobre cuentas suspendidas o en borrado.
  - El comentario tiene que ser de esa publicación: si no, 404.
- `CommentDto` añade `likeCount` y `likedByMe`, en la misma consulta del listado de comentarios (proyección JPQL con agregados, sin N+1). Test con `StatementCounter`.
- Límite de acciones con `UserActionLimiter`, como los «me gusta» de publicaciones.
- Borrado de cuenta (T24c): la purga borra sus «me gusta» y no cuentan durante el plazo de gracia, igual que los de publicaciones. Exportación (T24d): sección con los comentarios que le gustaron (id y fecha).
- Tests IT:
  - Dar y quitar el «me gusta», con idempotencia.
  - 404 si el comentario es de otra publicación.
  - 403/404 sin acceso a la publicación.
  - Bloqueo.
  - Recuento correcto con varias usuarias.
  - Purga.
  - El listado no busca en un listado global paginado: filtra por la publicación del test (lección de BUG-131).

## T50b — Frontend
- `PostComments.jsx`: corazón de contorno a la derecha de cada comentario (relleno y en color al darle). Debajo del texto, junto a la fecha, «N me gusta» si hay alguno.
- Actualización optimista con vuelta atrás si falla, como el «me gusta» de la publicación.
- Doble toque sobre el comentario = me gusta (opcional; solo si no choca con la pulsación larga del menú ⋯).
- Área de toque de 44 px aunque el icono se vea pequeño (DESIGN).
- Tests de Vitest (dar, quitar, error con vuelta atrás) y `/ui-review` de la hoja de comentarios.

## Preguntas para Yago (con recomendación)
1. **¿Avisa a la autora del comentario?** *Recomendación:* sí, junto con un aviso de «me gusta» en publicaciones, que hoy no existe. Agrupado como en T40c («A ana_trail y 4 más les gusta tu comentario») y con su interruptor en Ajustes → Notificaciones. Como hoy los «me gusta» no avisan de nada, se haría en una tarea aparte (T50c) para las dos cosas a la vez. **Hasta que Yago conteste, T50a y T50b sin notificación.**
2. **¿Se ve quién ha dado «me gusta»?** *Recomendación:* no en esta tarea; solo el número.
