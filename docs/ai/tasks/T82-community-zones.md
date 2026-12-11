# T82 — Lugar y zona de comunidad, y comunidades cercanas al crear

- **Estado:** hecho
- **Fase:** B · **Área:** comunidades · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P12 (brief C-4) · **Decisión:** D-064.2–3, modificada por **D-081**
- **Depende de:** — (la asignación de las comunidades actuales la revisa Yago en la PR)
- **Rama sugerida:** `feat/T82-community-zones`
- **Tamaño:** M

## Objetivo
Que cada comunidad tenga un lugar fiable (su municipio) del que salga su zona, para ofrecer las comunidades cercanas al crear otra, recomendar y dar densidad en Vigo.

## Alcance
### BD (V60)
- `zones` (`public_id`, nombre, `slug`, centro lat/lng, radio en km, país, activa). Semilla: **Vigo** y **Madeira**.
- `communities.zone_id` (la pone el backend) y el lugar: `city` (ya existía), `latitude`, `longitude` y `country` (el centro del municipio, con 2 decimales; nunca la posición de la usuaria).
- Las comunidades actuales no tienen lugar: reciben zona por su nombre o ciudad con la regla de D-064.2 (Vigo y municipios del área; Madeira/Funchal; el resto, nula). **La PR lista el resultado previsto** para que Yago lo revise con la consulta de producción.
### Backend
- Crear comunidad exige `place` (`name`, `province`, `country`, `latitude`, `longitude`). La zona es la activa más cercana cuyo radio contiene el centro; si no hay, queda sin zona.
- `PATCH` de la comunidad acepta `place` (capitanas). No se puede dejar sin lugar.
- Panel: CRUD de zonas; al crear o editar una, se reasignan las comunidades con lugar.
- `GET /api/places/communities?lat=&lng=`: comunidades de la misma zona o a menos de `asaltamontes.community.nearby-km` (20), las verificadas primero, como mucho 5.
- Recomendaciones: entran las comunidades con zona o con lugar; un lugar cerca del centro de la zona de la usuaria cuenta como su ciudad.
### Frontend
- Crear en dos pasos, con el mismo formulario guiado que crear quedada (barras de progreso arriba, «Siguiente» fijo abajo, validación por paso; Yago, PR 454): foto, nombre y descripción → «Siguiente»; lugar (buscador de municipios con Photon, cercanos primero, o «Usar mi ubicación») con las comunidades cercanas y «Unirme» → «Crear comunidad». Volver (barras o cabecera) no pierde lo escrito.
- Ajustes de la comunidad: cambiar el lugar con el mismo selector.
- Panel: Zonas (sin bandeja de peticiones).

## Criterios de aceptación
- [x] No se crea una comunidad sin lugar; la zona se asigna sola.
- [x] Al elegir el lugar se ofrecen las comunidades cercanas antes de crear, sin bloquear.
- [x] Editar una zona reasigna las comunidades con lugar.
- [x] No queda nada de «Mi zona no está».

## Tests requeridos
- IT de la migración (casos de la regla), de crear con y sin lugar, de la zona más cercana, de las cercanas, de la reasignación y del cambio por capitanas. Componentes. `/ui-review`.
