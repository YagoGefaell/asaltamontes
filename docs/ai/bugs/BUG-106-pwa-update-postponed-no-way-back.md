# BUG-106 — Si se pospone una actualización de la app, no hay forma de instalarla después

- **Estado:** resuelto (PR fix/BUG-106)
- **Severidad:** media
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/pwa
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-06, Yago usando la app

## Dónde
- `frontend/src/hooks/usePwaUpdate.js`: `dismiss()` pone `needRefresh` a `false` y nada más.
- `frontend/src/shared/components/PwaStatus.jsx`: la franja «Versión nueva · Actualizar · Más tarde» es el único sitio que ofrece actualizar.

## Qué pasa
Con una versión nueva desplegada, sale la franja. Si se pulsa «Más tarde», desaparece y el estado se pierde: `onNeedRefresh` no vuelve a dispararse para el mismo service worker en espera, así que el aviso no reaparece en esa sesión y **no hay ningún otro sitio desde el que actualizar**. Con la app instalada (iPhone) puede no cerrarse del todo en días, así que la usuaria se queda en una versión vieja sin saberlo, y se mezclan front viejo y backend nuevo.

## Cómo reproducir
1. Abrir la app, desplegar una versión nueva y esperar a la franja (o forzar `registration.update()`).
2. Pulsar «Más tarde».
3. Buscar en Ajustes cómo actualizar: no hay nada. La franja no vuelve hasta recargar del todo.

## Arreglo propuesto
- El estado «hay versión nueva» pasa a un contexto compartido (un único `registerSW` para toda la app; hoy lo registra `PwaStatus`), separado del «la franja se ha ocultado».
- **Ajustes:** fila «Versión de la app» con la versión actual (de `package.json` / hash del build en `import.meta.env`) y, si hay una nueva en espera, «Actualizar ahora» (misma acción que la franja). Sin versión nueva: «Buscar actualizaciones», que llama a `registration.update()` y dice «Ya tienes la última versión» si no hay nada.
- Opcional: punto en el icono de Ajustes del perfil mientras haya una actualización pendiente; la franja vuelve a salir en la siguiente apertura de la app (no en cada pantalla).
- Tests: tras «Más tarde», Ajustes ofrece «Actualizar ahora» y llama a `updateSW(true)`; sin versión nueva ofrece «Buscar actualizaciones».
- UI: `/ui-review /settings`.
