# T41 — Editar mensajes propios

- **Estado:** pendiente (a futuro, sin fecha)
- **Fase:** después de la demo (o antes si Yago lo adelanta)
- **Depende de:** T29ac (menú del mensaje), T29ad (borrar mensajes propios, mismo patrón de permisos)
- **Rama sugerida:** `feat/T41a-edit-messages-api`, `feat/T41b-edit-messages-front`
- **Cierra bugs:** —
- **Tamaño:** M (dos PRs: backend y frontend)
- **Origen:** Yago, 2026-11-06: «a futuro, una opción más para mensajes debería ser editar». Reglas en `DECISIONS.md` D-034

## Objetivo
Corregir una errata o un dato (hora, lugar) sin tener que borrar el mensaje y escribirlo de nuevo.

## Alcance
### Backend (T41a)
- `PATCH /api/conversations/{publicId}/messages/{publicId}` con `{ content }`. Solo la autora, solo mensajes de texto no borrados y como mucho **15 minutos** después del envío (el servidor manda, con su reloj). Misma validación de contenido que al enviar.
- Migración Flyway (`/new-migration`): `messages.edited_at timestamptz null`. El DTO del mensaje gana `editedAt`.
- WebSocket: evento `MESSAGE_EDITED` a quienes estén en el chat (después del commit, como el resto), con el contenido nuevo y `editedAt`.
- Si el mensaje es el último del chat, la vista previa de la lista de chats se actualiza.
- Usuaria silenciada o fuera del chat, o chat en modo «solo moderación» sin ser del equipo (T37): no puede editar, igual que no puede enviar.
- Límite de frecuencia por usuaria, como el resto de escrituras del chat.

### Frontend (T41b)
- «Editar» en el menú del mensaje (`PopoverMenu`) solo en los propios con menos de 15 minutos.
- El compositor pasa a modo edición: muestra el texto actual, una franja «Editando mensaje» con ✕ para cancelar, y guarda al enviar. Error en línea si se ha pasado el plazo.
- «Editado» junto a la hora del mensaje, en el estilo secundario de la hora.

## Fuera de alcance
- Historial de versiones visible.
- Editar fotos o adjuntos.
- La moderación editando mensajes ajenos (solo borra).

## Criterios de aceptación
- [ ] La autora edita en los 15 minutos y todas las participantes lo ven al momento con «Editado».
- [ ] Pasados 15 minutos, otra usuaria o un mensaje borrado → error de dominio (403/409), nunca 500.
- [ ] `/ui-review /messages` (390 y 360 px, claro y oscuro).

## Tests requeridos
- IT de permisos (autora, otra participante, moderación, fuera de plazo, silenciada, mensaje borrado) y del evento WebSocket.
- Test del frontend: menú con y sin «Editar», modo edición y cancelar.

## Notas y riesgos
- Toca permisos sobre mensajes: pasar `security-reviewer` en T41a.
- Las denuncias guardan su copia del texto (`reports.content_snapshot`): editar no altera una denuncia ya hecha.
