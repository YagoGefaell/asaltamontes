# T39 — Las listas cargan más solas al llegar al final

- **Estado:** hecho (PR `feat/T39-infinite-scroll`)
- **Fase:** pulido de la demo
- **Depende de:** —
- **Origen:** Yago, 2026-11-05: «cuando scrollee pida más contenido; en el feed tiene sentido que de primeras cargues 10 publicaciones y que al hacer scroll pidas más»

## Qué se hizo
- `shared/ui/LoadMore`: cuando el final de la lista está a unos 400 px, pide la siguiente página (`IntersectionObserver`, hook `shared/hooks/useLoadMoreOnView`). El botón «Cargar más» se mantiene para usarlo con teclado o lector de pantalla y para reintentar tras un error.
- **Listas migradas:** Inicio (10 por página), Explorar y Quedadas, que ya lo hacían cada una a su manera, más publicaciones, quedadas y comunidades del perfil y de la comunidad, notificaciones, seguidoras y seguidas, Buscar («Ver todas»), mis comunidades, chats, participantes de un grupo, asistentes de una quedada, comentarios, ajustes de comunidad (miembros, solicitudes, registro de moderación) y Moderación (denuncias, feedback, verificaciones, invitaciones).
- **Test `src/infinite-scroll.test.js`:** falla si vuelve a aparecer un «Cargar más» fuera de `LoadMore`.

## Fuera
- El historial del chat ya cargaba los mensajes antiguos al subir (BUG-053).
