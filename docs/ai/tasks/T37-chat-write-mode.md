# T37 — Chats en los que solo escribe la moderación

- **Estado:** **Se reformula (D-052.6, 2026-11-30)**: el chat de comunidad se archiva (T65c), así que el modo de escritura queda para grupo y quedada. Antes: pendiente (spec de Yago 2026-11-04). T37a (backend) hecha: `PUT /api/conversations/{id}/write-mode`, `GroupDetailsDto.writeMode/canWrite`, mensaje de sistema `WRITE_MODE_CHANGED`, `CHAT_WRITE_MODE_CHANGED` en el log de moderación. T37b (frontend) hecha: interruptor en la info del chat (comunidad, quedada y grupo), compositor sustituido por «Solo … puede escribir en este chat» y cambio en vivo con el mensaje de sistema. El interruptor en Ajustes de la comunidad va en T29an
- **Fase:** pulido de la demo
- **Depende de:** —
- **Rama sugerida:** `feat/T37a-chat-write-mode` (backend), `feat/T37b-chat-write-mode-front`
- **Cierra bugs:** —
- **Tamaño:** M → 2 PRs

## Objetivo
En comunidades grandes, poder dejar un chat en modo **«Solo la moderación puede escribir»** (como «Solo admins» de WhatsApp): el resto lee. Decisión: **D-033**.

## Quién lo activa y quién escribe
| Chat | Lo activan | Escriben con el modo activo |
|---|---|---|
| Comunidad | Propietaria y moderadoras | Propietaria y moderadoras |
| Grupo normal | Admins del grupo | Admins del grupo |
| Quedada | Organizadora | Organizadora |

## Alcance
### Backend (permisos: pasar `security-reviewer`)
- Migración Flyway (`/new-migration`): `conversations.write_mode varchar(10) NOT NULL DEFAULT 'ALL'`, con `CHECK (write_mode IN ('ALL','STAFF'))`.
- Endpoint para cambiarlo (`PATCH /api/conversations/{publicId}/settings` o el que ya exista para los ajustes del grupo), con la jerarquía de la tabla. Se registra en el log de moderación de la comunidad cuando aplica.
- `MessageService.processIncomingMessage`: con `STAFF`, quien no sea del equipo recibe el error de dominio («Solo la moderación puede escribir en este chat»), igual que una silenciada. Lo comprueban `CommunityChatService`, `EventChatService` y los grupos.
- DTO del chat y del grupo: `writeMode` y `canWrite` (que ya existe para la silenciada) para que el front no tenga que deducirlo.
- Aviso a las participantes por WebSocket al cambiar el modo (el compositor cambia sin recargar), y un mensaje de sistema «La moderación ha limitado quién puede escribir».

### Frontend
- Ajustes de comunidad (T29an), info del grupo y detalle o ajustes de la quedada: `ToggleSwitch` «Solo la moderación puede escribir» (en grupos «Solo admins»; en quedadas «Solo la organizadora»).
- En el chat, sin permiso para escribir: en lugar del compositor, un texto centrado «Solo la moderación puede escribir en este chat» (DESIGN, Chat).

## Criterios de aceptación
- [ ] Con el modo activo, una miembro normal no puede enviar por WebSocket ni por ninguna otra vía (test de integración), y el equipo sí.
- [ ] Cambiar el modo lo puede hacer solo quien indica la tabla (403 al resto, test).
- [ ] Las participantes conectadas ven el cambio al momento.
