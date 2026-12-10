# T90 — Perfil: seguidoras privadas y quedadas asistidas (D-072)

- **Estado:** hecho
- **Fase:** A · **Área:** navegación · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P10 (brief I-1, P-2) · **Decisión:** D-072 (perfil), D-058
- **Depende de:** T79 para el número y la lista de asistidas
- **Ajuste (D-074.4):** la parte de Inicio pasa a **T59c** (misma pantalla, misma PR); esta ficha queda solo con el perfil.
- **Rama sugerida:** `feat/T90-profile-privacy`
- **Tamaño:** M

## Contexto
- Inicio ya empieza con la franja «Próximas cerca de ti» (T59a/b) y debajo el feed. La barra ya es Inicio·Quedadas·+·Comunidades·Perfil (T63).
- `Profile.jsx` muestra seguidoras y siguiendo a todo el mundo.

## Alcance
- ~~Inicio~~ → T59c.
- **Perfil (D-072):**
  - Contadores y listas de seguidoras y siguiendo **solo para ella**: el DTO público no los incluye y las listas de otra persona no se sirven (403 o página vacía como hoy en perfiles privados: decidir en la PR con `security-reviewer`).
  - En público: **número** de quedadas asistidas (confirmadas), logros que ella publique (cuando existan) y sus comunidades.
  - **Lista de quedadas asistidas:** solo ella y sus amigas (seguimiento mutuo). El resto ve solo el número.
- `security-reviewer`: cambia qué datos personales devuelve el perfil.

## Criterios de aceptación
- [x] ~~Nadie más que ella ve sus contadores ni sus listas de seguidoras y siguiendo, en ningún endpoint.~~ Revertido por Yago en la revisión de #445 (D-079): seguidoras y siguiendo son públicos, también en un perfil privado.
- [x] La lista de asistidas solo la ven ella y sus amigas; el número, todas (en la API).

## Tests requeridos
- Componentes de Inicio y Perfil; IT del DTO de perfil si cambia. `/ui-review`.

## Decisiones en la PR (#445)
- **Seguidoras y siguiendo, como antes de T90** (Yago, D-079): contadores y listas igual que en `main` (contadores siempre; listas de un perfil privado, solo para ella y sus seguidoras aceptadas).
- **Asistidas:** `GET /api/users/{username}/events/attended` (ella y sus amigas; 403 al resto, 404 si no existe o hay bloqueo). Cada quedada se filtra además con las reglas de visibilidad de quien mira, así que una amiga puede ver menos quedadas que el número.
- El número (`attendedCount`, en `/api/users/me` y en el perfil ajeno) cuenta las quedadas publicadas en las que sigue apuntada y su asistencia está confirmada (`attended = true`, D-063).
- **Sin acceso en el perfil todavía** (D-079): la cabecera no muestra el número ni enlaza la lista; las pantallas `/me/attended` y `/users/:username/attended` existen y las enlazará el perfil desplazable (ficha pendiente).
