# BUG-126 — Los avatares de la tarjeta incluyen cuentas suspendidas que el listado de asistentes oculta

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-11, bug-hunt de events (lectura de código)

## Dónde
`event/repository/EventSearchRepositoryImpl.java` `withAttendeePreviews` (SQL nativo: solo `u.deletion_requested_at IS NULL`) frente a `EventAttendeeRepository.findAttendees` (`ActiveAccount.U`).

## Qué pasa
El detalle excluye cuentas borradas y suspendidas (`ActiveAccount.U`), pero la vista previa de las tarjetas solo excluye las que han pedido el borrado. Una asistente suspendida (temporal o permanente) sigue apareciendo como avatar en el listado, y su username enlaza a un perfil no disponible; la tarjeta enseña a alguien que luego no está en 'Ver todas'.

## Cómo reproducir
Suspender a una asistente GOING y abrir `GET /api/events`: aparece en `attendeePreview`, no en `/attendees`.

## Arreglo propuesto
Añadir al SQL nativo `u.deleted_at IS NULL AND u.suspended_permanently = false AND (u.suspended_until IS NULL OR u.suspended_until <= now())`. Test.
