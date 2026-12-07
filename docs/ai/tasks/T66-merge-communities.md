# T66 — Fusionar comunidades desde el panel

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T65c (chat archivado: así no hay que fusionar chats activos)
- **Rama sugerida:** `feat/T66-merge-communities`
- **Tamaño:** M
- **Brief:** C-7, P4. Decisiones: D-052.16

## Objetivo
Resolver las comunidades duplicadas («Vigo y alrededores ESP» y «Asaltamontes Vigo») y tener la herramienta para las siguientes.

## Alcance
### Backend
- `POST /api/admin/communities/{keepSlug}/merge` con `{ fromSlug, newName? }`, solo ADMIN, en una transacción:
  - miembros: pasan a la que se conserva sin duplicar; si estaba en las dos, se queda el rol más alto. Bloqueos y expulsiones de la que se conserva prevalecen: quien estaba expulsada de ella no entra por la fusión. Silencios y solicitudes pendientes también pasan;
  - quedadas (pasadas y futuras) y publicaciones pasan a la que se conserva;
  - la absorbida queda marcada `merged_into_id` y su slug **redirige** (`301` en el API de detalle y redirección en el frontend), sin aparecer en listas ni búsquedas;
  - recálculo de `member_count` y de las estadísticas;
  - entrada en el registro de auditoría de administración.
- Notificación a las miembros de la absorbida («Vigo y alrededores ahora es Asaltamontes Vigo»).
- Previsualización `GET …/merge-preview?fromSlug=` con lo que se movería (números), para confirmar.
### Frontend
- En el panel: comunidad → «Fusionar con…», previsualización y confirmación en hoja inferior (acción irreversible).
### Operación
- **El renombrado lo hace la administración y no quita el sello** (D-060.6, D-074.4).
- **La ejecuta Yago en producción** (D-052.16): conservar «Vigo y alrededores ESP», renombrarla a «Asaltamontes Vigo». La PR incluye los pasos.

## Criterios de aceptación
- [x] Tras la fusión, miembros, quedadas y publicaciones están en la que se conserva, sin duplicados.
- [x] El slug antiguo redirige.
- [x] Una expulsada de la que se conserva no entra por la fusión.
- [x] Queda en el registro de auditoría.

## Tests requeridos
- Integración con miembros en las dos, roles distintos, expulsadas, quedadas futuras con asistentes y publicaciones; redirección; permisos (solo ADMIN).

## Cómo quedó (PR)
- Migración **V55**: `communities.merged_into_id` (FK a `communities` con `ON DELETE CASCADE`: si se borra la que se conserva, la cáscara vacía se va con ella), sin autofusión e índice parcial.
- `CommunityMergeService` (una transacción, filas de las dos comunidades bloqueadas en orden de id). Endpoints en `AdminCommunityMergeController` (`@PreAuthorize ADMIN` y comprobación en el servicio).
- **Roles:** en las dos se queda el más alto, pero la que se conserva mantiene **una sola propietaria**: la propietaria de la absorbida entra como moderadora. Interpretación de Claude, se confirma en la PR.
- **Expulsiones:** prevalecen las de la que se conserva (quien estaba expulsada no entra y sale de sus quedadas «Solo miembros», como en una expulsión). Las expulsiones de la absorbida pasan como expulsiones.
- **Silencios:** pasan (salvo a la propietaria); quien tenía un silencio en cualquiera de las dos queda silenciada.
- **Quedadas:** pasan todas; las que tienen una visibilidad distinta del ajuste de la que se conserva la mantienen marcada como elegida (D-076). También pasa el registro de moderación (motivos de expulsión, espera tras un rechazo). Las solicitudes de sello pendientes de la absorbida se cancelan.
- **Privada en pública: no** (`409`). Las publicaciones de una comunidad se ven según la visibilidad de la comunidad, así que fusionar una privada en una pública las enseñaría a todas (también en Explorar). Su propietaria la hace pública antes, o no se fusiona. Hallazgo de `security-reviewer`.
- Quien estaba expulsada solo de la absorbida y es miembro de la que se conserva **sigue** (prevalece la que se conserva); la previsualización lo cuenta. Se confirma en la PR.
- El chat archivado de la absorbida no se toca: sus participantes lo siguen teniendo, pero ya no tiene moderación (la absorbida no tiene miembros) ni enlace desde la comunidad.
- La absorbida desaparece de búsquedas, recomendaciones, cifras del panel y de toda acción (404 por id público); su slug responde `301` y el frontend ya movía a la URL canónica cuando el slug devuelto es otro.
- Notificación `COMMUNITY_MERGED` («X ahora es Y») sin actora y sin interruptor en Ajustes.
- En el panel: tarjeta «Fusionar comunidades» en Verificaciones (con «Renombrar» y «Retirar un sello»), con la previsualización en la hoja de confirmación.

## Notas y riesgos
- Permisos de administración y datos de miembros: `security-reviewer`.
- El nombre «Asaltamontes Vigo» lo tiene hoy la absorbida (`uk_communities_name`): renombrar la absorbida antes, dentro de la misma transacción.
