# T89 — Tarjeta de recuerdo compartible

- **Estado:** hecho (T89a #495; T89b en PR)
- **Fase:** B · **Área:** quedadas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P5 (brief D-2, D-3) · **Decisión:** D-067.2 (lo que se ve sin sesión)
- **Depende de:** T79, T60 (enlace público)
- **Rama sugerida:** dividir: `feat/T89a-event-photos-backend`, `feat/T89b-memory-card-front`
- **Tamaño:** M

## Alcance
- Tras confirmar asistencia: subir fotos a la quedada (reutiliza `media`, propósito nuevo).
- Tarjeta «Recuerdo» generada en el cliente (canvas) en formato historia (1080×1920): fecha, lugar (ciudad o nombre del punto si es pública), comunidad, nº de asistentes, la foto elegida y «Próxima: [fecha]» con el enlace público de la siguiente (serie o comunidad). Se entra con «Compartir recuerdo» y el botón es «Guardar imagen»: en móvil, la hoja de compartir solo con la imagen (Guardar en Fotos, historias); en escritorio, se descarga (revisión de Yago en #498).
- Nunca nombres de otras asistentes en la imagen; caras solo si ella elige la foto.

## Sub-PRs
### T89a — Backend (fotos y datos de la tarjeta)
- Migración `event_photos` (evento, media, quien la sube; borrado en cascada con la imagen o la quedada).
- Propósito de media `EVENT_PHOTO`, servido **firmado** como las fotos de publicaciones (nginx `auth_request`).
- `POST/GET /api/events/{id}/photos`, `DELETE /api/events/{id}/photos/{photoId}`: solo quien fue (`attended = true`); máx. 10 por persona y quedada; borra la suya o, como moderación, quien gestiona la asistencia. La galería no dice quién subió cada foto (solo `mine`) y oculta las de cuentas bloqueadas.
- `GET /api/events/{id}/memory`: tipo, fecha, lugar (punto si es pública; si no, ciudad), distancia, comunidad (solo si es pública), nº de apuntadas (`attendeeCount`, el «van» que ya ve; el «fueron» no es público, #414) y la siguiente quedada pública de la serie o, si no, de la comunidad. Sin título (texto libre que puede nombrar a alguien).
### T89b — Front
- En la ficha de una quedada a la que fue: subir fotos y galería; tarjeta canvas 1080×1920 con la foto elegida; «Compartir» (Web Share con archivo o descarga). `/ui-review`.
- Hecho: sección «Fotos» en la ficha (solo con `myAttended`; borrar la suya, o cualquiera quien marca la asistencia, con confirmación) y pantalla `/events/:id/memory` (vista previa, elegir foto o «Sin foto», «Compartir» / «Descargar imagen»). La tarjeta solo pinta lo de `GET /memory`; colores fijos en `tokens.css` (`--memory-card-*`).

## Fuera de alcance
- Publicación `recuerdo_quedada` en el feed (Q2, brief D-3).

## Criterios de aceptación
- [x] Solo quien ha confirmado asistencia sube fotos y genera la tarjeta.
- [x] La tarjeta no contiene nombres ni el punto de una quedada no pública.
- [x] El enlace de la tarjeta abre la siguiente quedada (pública).

## Tests requeridos
- IT de la subida (permisos). Componente de la tarjeta (contenido). `/ui-review`.
