# BUG-151 — El mapa dice «1 quedada» cuando hay 2: las quedadas sin coordenadas no salen

- **Estado:** abierto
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
