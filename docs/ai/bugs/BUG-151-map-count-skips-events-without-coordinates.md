# BUG-151 — El mapa dice «1 quedada» cuando hay 2: las quedadas sin coordenadas no salen

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código; probable causa del caso «8 de Marzo» en Coruxo)
- **Área:** backend/events
- **Tarea que lo resuelve:** T57b (no se publica sin coordenadas y las futuras sin ellas pasan a borrador)
- **Detectado:** 2026-11-30, análisis de diferencias del brief (P3, E-7)

## Dónde
`backend/.../event/repository/EventSearchRepositoryImpl.java:239`: el filtro por rectángulo (`between latitude …`) deja fuera las quedadas con `latitude` nula. `latitude/longitude` son opcionales al crear (V5).

## Qué pasa
El contador del mapa cuadra con lo que devuelve el servidor, pero no con las quedadas que existen: las que se crearon sin punto en el mapa no aparecen ni cuentan.

## Cómo reproducir
Crear dos quedadas en la misma ciudad, una sin punto en el mapa, y abrir el mapa.

## Arreglo propuesto
T57b: coordenadas obligatorias para publicar y migración de las futuras sin ellas a borrador (D-052.8). Test: el contador coincide con las publicadas de la zona.

## Resolución (2026-12-15)
T57b (V47) dejó en borrador las futuras sin punto y exige punto para publicar con `publish: true`, pero una alta **sin** `publish` seguía publicando sin pedir nada (camino de transición hasta el formulario nuevo, T64, ya hecho). Por ahí aún podían publicarse quedadas sin coordenadas que el mapa no muestra.
- `publish` ausente se trata como `true`: `422 EVENT_INCOMPLETE` si falta el punto, la distancia, el nivel o el terreno.
- `V65` repite el paso de V47 con las futuras publicadas desde entonces sin punto real (a borrador y aviso a la organizadora).
- Tests: `EventDraftsIT.withoutPublish_itNeedsEverythingToo_soTheMapCountsEveryPublishedEvent` (la lista de la ciudad y el mapa muestran las mismas) y `EventDraftsMigrationIT.v65_*`.
