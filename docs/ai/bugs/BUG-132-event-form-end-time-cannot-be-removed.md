# BUG-132 — En el formulario de quedadas no se puede quitar la hora de fin una vez puesta

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/events
- **Tarea que lo resuelve:** ninguna (arreglado en la PR #326, a petición de Yago)
- **Detectado:** 2026-11-16, comentario de Yago en #326

## Dónde
`frontend/src/features/events/components/EventForm.jsx` (campo «Termina (opcional)», `datetime-local`).

## Qué pasa
Yago: una vez puesta la hora de inicio o de fin no se puede eliminar; si pone la de fin sin querer, no puede volver a «sin hora de fin». El selector nativo de `datetime-local` en el móvil no tiene botón de borrar y la app no ofrecía otro camino.

## Análisis (D-020)
- **Backend: correcto.** `PATCH` con `endsAt: null` explícito vacía el campo y ausente no lo cambia (`EventService.update`); lo cubre `EventControllerIT.patch_nullClearsEachOptionalField_andAbsentLeavesThemAlone` (incluye `endsAt`).
- **Payload del front: correcto.** `toUpdatePayload` envía `endsAt: null` si el campo queda vacío (`eventForm.test.js`).
- **Fallo: solo la interfaz.** No había forma de dejar el campo vacío en el móvil.
- La hora de **inicio** es obligatoria (400 si llega `null`): solo puede cambiarse, no quitarse; no se ofrece borrarla.

## Cómo reproducir
Móvil (Chrome Android / Safari iOS): crear una quedada, poner «Termina» y tratar de dejarlo vacío.

## Arreglo aplicado
Botón «Quitar hora de fin» bajo los campos de hora, visible solo cuando hay hora de fin. Test `eventForm.components.test.jsx` («lets her remove the end time once set»), que falla sin el arreglo.
