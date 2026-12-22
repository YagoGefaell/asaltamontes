# T122 — Quedada compartida: decir de quién es la página y distinguir los fallos

- **Estado:** hecho
- **Fase:** Arreglos de interfaz aprobados · 1. Lo que ve quien llega
- **Depende de:** —
- **Rama sugerida:** `feat/T122-shared-event-page-states`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Quien abre un enlace compartido sin cuenta debe saber de quién es la página y qué ha pasado si la quedada no se ve.

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/04.png`, `css/04.css`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- En `/quedada/:id`, sin sesión, una quedada no disponible muestra una frase suelta y un enlace con contraste 2,2 en oscuro.
- Si falla la conexión sale el mismo mensaje: el `catch` de `pages/events/PublicEvent.jsx` pone siempre `missing`.
- Archivos: `pages/events/PublicEvent.jsx`, `PublicEvent.css`, `shared/ui/EmptyState.jsx`, `assets/logo01.png`. Página creada en [T60](T60-public-event-link.md).

## Alcance
### Frontend
- **Cabecera:** logo (32 px) junto a «Asaltamontes Female». «Ya tengo cuenta» a 14 px, sin partirse en dos líneas y con 44 px de alto táctil.
- **No disponible:** título «Esta quedada no está disponible», texto «Puede que el enlace no sea correcto o que ya no sea pública.» y botón «Ir a Asaltamontes Female», que lleva a `/access`.
- **Fallo de conexión:** título «No se ha podido cargar la quedada», texto «Revisa tu conexión e inténtalo de nuevo.» y botón «Reintentar».
- El aviso de conexión se hace reutilizable (título y acción de reintentar por parámetro): lo usa [T127](T127-offline-notice.md).

## Fuera de alcance
- La tarjeta y el botón «Voy» de una quedada disponible.
- Los avisos sin conexión de las demás pantallas: T127.

## Criterios de aceptación
- [ ] Los dos casos muestran avisos distintos y cada uno tiene su prueba.
- [ ] «Reintentar» vuelve a pedir la quedada sin recargar la página.
- [ ] El aviso de conexión se puede reutilizar en T127.
- [ ] La quedada disponible queda igual, salvo la cabecera.
- [ ] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [ ] Textos en español, en femenino, cortos y sin jerga.
- [ ] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- `PublicEvent.test.jsx`: 404 → no disponible; fallo de red → aviso de conexión; reintentar con éxito pinta la quedada.

## Notas y riesgos
- No distinguir por el texto del error: `lib/api-client.js` pone `error.status` en las respuestas del servidor y `error.code` (`TIMEOUT`, `NETWORK_ERROR`) en algunos fallos de red; el «Failed to fetch» del navegador llega sin ninguno de los dos.
- Lo aprobado no dice qué sale con un error del servidor (5xx, 429). No debe decir «no está disponible»; proponer el texto en la PR.
- `EmptyState` se usa en muchas pantallas: no cambiar su aspecto por defecto.
- Hecho: con 5xx o 429 sale el aviso de conexión con el texto «Inténtalo de nuevo en un rato.» (propuesto en la PR). El aviso es `shared/ui/ConnectionNotice.jsx` (`title`, `description` opcional, `onRetry`).
