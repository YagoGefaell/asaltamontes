# T63 — Barra inferior con texto y menú «+ Crear»

- **Estado:** hecho (`feat/T63-nav-create-menu`)
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T58a (maqueta validada)
- **Rama sugerida:** `feat/T63-nav-create-menu`
- **Tamaño:** M
- **Brief:** Q-1, UX-9, UX-19, §7.1. Decisiones: D-052.10

## Objetivo
Que crear una quedada esté a un toque desde cualquier pantalla y que la barra se entienda sin adivinar iconos.

## Contexto
`shared/ui/NavBar.jsx`: Inicio · Buscar · Quedadas · Comunidades · Perfil, solo iconos (`DESIGN.md` §3). `+` en las cabeceras de Quedadas, Comunidades e Inicio (publicar).

## Alcance
- Barra (paso intermedio, D-052.10): **Inicio · Quedadas · + · Comunidades · Perfil**, **solo iconos** con `aria-label` (D-053.1: no se aplica UX-19). El «+» central destaca como acción, sin ser flotante.
- «+ Crear» abre una hoja inferior con cada opción, su icono y una línea (UX-9): **Quedada** (primera: «Organiza una salida y que se apunten»), **Publicación** («Comparte una foto o un aviso»). Logro y Pregunta llegan con sus fases.
- Fuera el `+` de la cabecera de Inicio y de Quedadas. Comunidades conserva el suyo para crear comunidad hasta C-4/C-5 (Fase 2).
- La búsqueda pasa a un icono en la barra superior de Inicio, Quedadas y Comunidades, que abre `/search` (hasta Explorar).
- **Icono de Mensajes de la cabecera con punto en lugar de número** (D-053.6), con el mismo `CountBadge` en modo punto que Notificaciones, y el punto de los dos **un poco más hacia dentro**, tapando algo más la esquina del icono (unos 2 px; ver `docs/ai/design/q1/q1.css`, `.dot`). El número sigue en el `aria-label` («Mensajes, 3 sin leer») y los chats silenciados no encienden el punto (D-049). El globo del icono de la app no cambia.
- Actualizar `DESIGN.md` §3 (barra, acción de crear, búsqueda).

## Criterios de aceptación
- [ ] Desde cualquier pantalla con barra, crear una quedada son 2 toques (Q-1).
- [ ] La barra es solo de iconos, con `aria-label`, contraste AA y zonas de 44 px (D-053.1, UX-20, UX-18).
- [ ] No queda ningún `+` duplicado en cabeceras.
- [ ] La búsqueda sigue accesible desde la barra superior.
- [ ] Mensajes muestra un punto (no un número) con no leídos sin silenciar, y el `aria-label` lleva el número.

## Tests requeridos
- `NavBar.test.jsx` actualizado; hoja de crear con sus opciones; `/ui-review`.
