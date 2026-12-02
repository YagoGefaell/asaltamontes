# T90 — Inicio: «Quedadas esta semana» primero y contadores de seguidoras

- **Estado:** pendiente
- **Fase:** A · **Área:** navegación · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P10 (brief I-1, P-2) · **Decisión:** D-072 (perfil), D-058
- **Depende de:** T59b (hecha), T59c; T79 para el número y la lista de asistidas
- **Rama sugerida:** `feat/T90-home-this-week`
- **Tamaño:** M

## Contexto
- Inicio ya empieza con la franja «Próximas cerca de ti» (T59a/b) y debajo el feed. La barra ya es Inicio·Quedadas·+·Comunidades·Perfil (T63).
- `Profile.jsx` muestra seguidoras y siguiendo a todo el mundo.

## Alcance
- Inicio: «Mis próximas» (si tiene) y «Quedadas esta semana» como bloque principal (no solo una franja), con «Ver todas»; el feed debajo con título «Lo que ha pasado».
- **Perfil (D-072):**
  - Contadores y listas de seguidoras y siguiendo **solo para ella**: el DTO público no los incluye y las listas de otra persona no se sirven (403 o página vacía como hoy en perfiles privados: decidir en la PR con `security-reviewer`).
  - En público: **número** de quedadas asistidas (confirmadas), logros que ella publique (cuando existan) y sus comunidades.
  - **Lista de quedadas asistidas:** solo ella y sus amigas (seguimiento mutuo). El resto ve solo el número.
- `security-reviewer`: cambia qué datos personales devuelve el perfil.

## Criterios de aceptación
- [ ] Lo primero en Inicio son las quedadas de la semana.
- [ ] Nadie más que ella ve sus contadores ni sus listas de seguidoras y siguiendo, en ningún endpoint.
- [ ] La lista de asistidas solo la ven ella y sus amigas; el número, todas.

## Tests requeridos
- Componentes de Inicio y Perfil; IT del DTO de perfil si cambia. `/ui-review`.
