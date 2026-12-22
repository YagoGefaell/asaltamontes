# BUG-230 — Buscar guarda el término en recientes con cualquier clic dentro de los resultados

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/search
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-22, bug hunt de búsqueda y Explorar (lectura de código)

## Dónde
`frontend/src/pages/search/Search.jsx` (`onClick={searching ? rememberOnResultClick : undefined}` en el `tabpanel`).

## Qué pasa
El `onClick` está en el contenedor de todo el panel, así que cualquier clic burbujea: «Reintentar» de un error, «Borrar búsqueda» del estado vacío, «Ver todas» o «Cargar más» guardan el término en «Recientes». Ejemplo: busca «xyzq» (sin resultados), pulsa «Borrar búsqueda» y «xyzq» queda en sus recientes. El comentario dice «tapping any result».

## Cómo reproducir
Buscar un texto sin resultados y pulsar «Borrar búsqueda»; enfocar el campo: aparece en Recientes.

## Arreglo propuesto
Guardar solo desde los resultados reales (pasar `onClick` a `UserCard`/`CommunityRow`/`EventCard`) o filtrar por `event.target.closest('a')`. Test en `Search.test.jsx`.
