# T82 — Zonas de comunidad y aviso de duplicado al crear

- **Estado:** hecho
- **Fase:** B · **Área:** comunidades · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P12 (brief C-4) · **Decisión:** D-064.2–3
- **Depende de:** — (la asignación de las comunidades actuales la revisa Yago en la PR)
- **Rama sugerida:** `feat/T82-community-zones`
- **Tamaño:** M

## Objetivo
Que cada comunidad tenga una zona fiable para avisar de duplicados, recomendar y dar densidad en Vigo.

## Alcance
### BD
- `zones` (`public_id`, nombre, `slug`, centro lat/lng, radio en km, país, activa). Semilla: **Vigo** y **Madeira**.
- `communities.zone_id` (nulo solo para las antiguas sin asignar). Migración de asignación con la regla de D-064.2 (Vigo y municipios del área; Madeira/Funchal; el resto, nulo). **La PR lista el resultado previsto** para que Yago lo revise con la consulta de producción.
- `zone_requests` (zona pedida, quién, cuándo, estado) para «mi zona no está».
### Backend
- Crear comunidad exige zona. `GET /api/zones`. Panel: CRUD de zonas y bandeja de peticiones.
- `GET /api/zones/{slug}/communities`: comunidades de la zona (las oficiales primero) para el aviso. (Planificado como `/api/communities/in-zone?zone=`; bajo `/api/zones` no choca con el slug de una comunidad llamada «In zone».)
- Las comunidades sin zona no salen en recomendaciones ni descubrimiento.
### Frontend
- Crear comunidad: primero la zona; si ya hay comunidades en ella, «Ya existe Asaltamontes Vigo (oficial). ¿Quieres unirte?» con Unirme y «Crear otra igualmente».
- Ajustes de la comunidad: cambiar de zona (capitanas).

## Criterios de aceptación
- [x] No se crea una comunidad sin zona.
- [x] Al elegir Vigo se ofrecen las comunidades de Vigo antes de crear.
- [x] La petición de zona llega al panel.

## Tests requeridos
- IT de la migración (casos de la regla), de crear con y sin zona, del aviso. Componentes. `/ui-review`.
