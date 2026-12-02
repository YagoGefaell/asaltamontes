# T66 — Fusionar comunidades desde el panel

- **Estado:** pendiente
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
- [ ] Tras la fusión, miembros, quedadas y publicaciones están en la que se conserva, sin duplicados.
- [ ] El slug antiguo redirige.
- [ ] Una expulsada de la que se conserva no entra por la fusión.
- [ ] Queda en el registro de auditoría.

## Tests requeridos
- Integración con miembros en las dos, roles distintos, expulsadas, quedadas futuras con asistentes y publicaciones; redirección; permisos (solo ADMIN).

## Notas y riesgos
- Permisos de administración y datos de miembros: `security-reviewer`.
- El nombre «Asaltamontes Vigo» lo tiene hoy la absorbida (`uk_communities_name`): renombrar la absorbida antes, dentro de la misma transacción.
