# BUG-215 — «Borrar zona» se ofrece en zonas que nunca se pueden borrar

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** frontend/admin
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, lectura de código (bug hunt de administración y moderación)

## Dónde
`frontend/src/pages/admin/AdminZones.jsx:128`, `:169`, `backend/src/main/java/io/github/yagogefaell/asaltamontes/community/repository/ZoneRepository.java:79`

## Qué pasa
El botón sale con `communityCount === 0`, que cuenta solo comunidades vivas; el borrado se niega si apunta a la zona cualquiera, también borradas o fusionadas (conservan `zone_id`). La pantalla dice «0 comunidades» y al borrar responde «Tiene comunidades: desactívala.».

## Cómo reproducir
Crear una zona, una comunidad dentro, borrar la comunidad y borrar la zona. Verificar con un test de integración de `ZoneService.delete`.

## Arreglo propuesto
Que el panel reciba si la zona se puede borrar (mismo criterio que `isInUse`) y oculte el botón si no.
