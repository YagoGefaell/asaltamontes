# T92 — Límite de contenido pagado

- **Estado:** pendiente
- **Fase:** C (la primera de la fase) · **Área:** marcas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** M5 · **Decisión:** T8, D-028
- **Depende de:** T91, T85
- **Rama sugerida:** `feat/T92-paid-content-cap`
- **Tamaño:** S

## Alcance
- En el feed y en «Quedadas esta semana», como máximo **1 elemento patrocinado de cada 10** (`asaltamontes.ads.max-ratio`), colocado solo por contexto (comunidad, zona de la quedada, fecha), nunca por perfil.
- Nunca en la primera posición de «Quedadas esta semana» salvo que sea de su zona y de esa semana.

## Criterios de aceptación
- [ ] Con muchos patrocinados, nunca más de 1 de cada 10.
- [ ] La colocación es igual para dos usuarias con perfiles distintos en la misma zona.

## Tests requeridos
- Unitarios de la intercalación; IT con dos perfiles distintos.
