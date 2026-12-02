# T93 — Informe agregado para marcas

- **Estado:** pendiente
- **Fase:** C · **Área:** marcas, métricas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** M4 · **Decisión:** D-063 (solo asistencias confirmadas), D-073 (umbral 5, agregado por campaña o mes, «Veces que se vio el código»)
- **Depende de:** T91, T69c (absorbe T81)
- **Rama sugerida:** `feat/T93-brand-report`
- **Tamaño:** M (`security-reviewer`: anonimización)

## Alcance
- Panel: por marca, agregado **por campaña o por mes** (nunca por quedada suelta): impresiones, clics, asistentes únicas confirmadas y **«Veces que se vio el código»** (nunca «canjes»). Toda cifra por debajo de **5** se muestra como «< 5». Umbral en la configuración.
- Exportar CSV y PDF (generado en el servidor o con impresión del navegador), sin ningún dato individual.

## Criterios de aceptación
- [ ] Ninguna cifra por debajo de 5 se muestra exacta y no hay desglose por quedada.
- [ ] La palabra «canjes» no aparece en el informe.
- [ ] Las asistentes son solo las confirmadas.
- [ ] El archivo exportado no contiene nombres, ids ni fechas por persona.

## Tests requeridos
- IT de agregación y umbral; prueba del CSV.
