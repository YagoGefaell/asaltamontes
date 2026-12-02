# T93 — Informe agregado para marcas

- **Estado:** pendiente — **bloqueada por D13** (umbral; recomendación: 5)
- **Fase:** C · **Área:** marcas, métricas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** M4 · **Decisión:** D-063 (solo asistencias confirmadas), D13 pendiente
- **Depende de:** T91, T81
- **Rama sugerida:** `feat/T93-brand-report`
- **Tamaño:** M (`security-reviewer`: anonimización)

## Alcance
- Panel: por marca y campaña (rango de fechas), impresiones, clics, asistentes únicas confirmadas y canjes. Toda cifra por debajo del umbral se muestra como «< N».
- Exportar CSV y PDF (generado en el servidor o con impresión del navegador), sin ningún dato individual.

## Criterios de aceptación
- [ ] Ninguna cifra por debajo del umbral se muestra exacta.
- [ ] Las asistentes son solo las confirmadas.
- [ ] El archivo exportado no contiene nombres, ids ni fechas por persona.

## Tests requeridos
- IT de agregación y umbral; prueba del CSV.
