# BUG-214 — Gestión de miembros: tras expulsar, «Cargar más» se salta a una persona

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código y test temporal (bug hunt de administración y moderación)

## Dónde
`frontend/src/pages/communities/settings/MemberAdminList.jsx:62`, `:131`

## Qué pasa
La lista pagina por número de página (20). Las expulsadas salen del listado del backend, así que cada expulsión desplaza las siguientes una posición y la página siguiente se salta tantas personas como expulsadas. No aparecen hasta recargar.

## Cómo reproducir
Comunidad con más de 20 miembros: expulsar a una de la primera página y pulsar «Cargar más». Reproducido con un test temporal (41 miembros: la que pasa a la posición 20 no sale).

## Arreglo propuesto
Tras expulsar, al pedir más volver a pedir la última página ya cargada (el filtro de repetidas por `username` ya existe).
