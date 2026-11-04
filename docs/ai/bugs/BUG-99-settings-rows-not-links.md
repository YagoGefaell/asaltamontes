# BUG-99 — Las filas de Ajustes no son enlaces ni botones accesibles

- **Estado:** resuelto (PR `fix/BUG-99-98-a11y`)
- **Severidad:** media
- **Confianza:** confirmado (lectura de código; lo señaló el agente de T29z)
- **Área:** frontend/settings
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, junto con BUG-98 si encaja)
- **Detectado:** 2026-11-04, al convertir en pantallas las hojas de Ajustes (#222)

## Dónde
`frontend/src/pages/settings/SettingsMenu.jsx` y el componente de fila que usa (`li` con `onClick`).

## Qué pasa
Las filas que navegan son `li` con `onClick`, sin `role`, sin `tabIndex` y sin teclado: no se pueden alcanzar con Tab, no se anuncian como enlaces, no se abren en una pestaña nueva ni muestran su destino. Las que antes abrían una hoja tenían `role="button"` y Enter/Espacio; al pasar a pantallas propias (T29z) lo perdieron.

## Arreglo propuesto
Decisión de Yago (2026-11-04): las filas que **navegan** son enlaces de verdad (`<Link>`); las que **ejecutan una acción** (cerrar sesión, etc.), `<button>`, ambos accesibles con teclado y con foco visible (`:focus-visible`). Revisar el resto de listas de filas de la app con el mismo patrón. Test: Tab alcanza cada fila, Enter la activa, el enlace tiene `href`. Se cierra en la misma PR que BUG-98 si encaja.
