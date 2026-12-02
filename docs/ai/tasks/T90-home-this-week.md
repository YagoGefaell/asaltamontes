# T90 — Inicio: «Quedadas esta semana» primero y contadores de seguidoras

- **Estado:** pendiente — **bloqueada por D10** (decisión pendiente)
- **Fase:** A · **Área:** navegación · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P10 (brief I-1, P-2) · **Decisión:** D10 pendiente (recomendación: contadores y listas solo para la propia usuaria)
- **Depende de:** T59b (hecha), T59c
- **Rama sugerida:** `feat/T90-home-this-week`
- **Tamaño:** M

## Contexto
- Inicio ya empieza con la franja «Próximas cerca de ti» (T59a/b) y debajo el feed. La barra ya es Inicio·Quedadas·+·Comunidades·Perfil (T63).
- `Profile.jsx` muestra seguidoras y siguiendo a todo el mundo.

## Alcance (a cerrar con D10)
- Inicio: «Mis próximas» (si tiene) y «Quedadas esta semana» como bloque principal (no solo una franja), con «Ver todas»; el feed debajo con título «Lo que ha pasado».
- Perfil: si D10 se confirma, contadores y listas de seguidoras/siguiendo solo para ella; en público, «quedadas asistidas» y comunidades.

## Criterios de aceptación
- [ ] Lo primero en Inicio son las quedadas de la semana.
- [ ] Contadores según D10.

## Tests requeridos
- Componentes de Inicio y Perfil; IT del DTO de perfil si cambia. `/ui-review`.
