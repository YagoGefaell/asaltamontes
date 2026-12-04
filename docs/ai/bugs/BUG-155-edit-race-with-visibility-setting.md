# BUG-155 — Una edición a la vez que un cambio de ajuste vuelve a escribir la visibilidad vieja

- **Estado:** resuelto (PR `fix/BUG-155-edit-race-visibility`)
- **Severidad:** baja
- **Confianza:** probable (carrera)
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-03, `security-reviewer` de T95 (lectura de código)

## Dónde
`EventRepository.setFutureVisibilityOfCommunity` / `setFuturePersonalVisibility` (UPDATE nativo, T94) y `EventService.update` (`saveAndFlush`).

## Qué pasa
El UPDATE masivo de un cambio de ajuste no sube `version`. Si a la vez se edita la quedada (aunque sea solo el título), el `saveAndFlush` escribe todas las columnas, incluida la `visibility` que cargó antes. La comprobación de versión pasa, así que queda la visibilidad vieja (p. ej. PUBLIC con `visibility_custom = false` en una comunidad «Solo miembros») hasta el siguiente cambio de ajuste.

## Arreglo propuesto
Añadir `version = version + 1` a los dos UPDATE nativos. La edición concurrente fallará con 409 (`@Version`), que ya maneja el front. Test: cargar la quedada, cambiar el ajuste y guardar la edición → 409.

## Resolución
Los dos UPDATE nativos suben `version`. Test `EventVisibilitySettingRaceIT` (falla sin el arreglo): una entidad cargada antes del cambio de ajuste no se puede guardar (bloqueo optimista → 409 en la API).
