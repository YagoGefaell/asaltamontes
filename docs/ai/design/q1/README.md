# Maquetas de la Fase Q1 (T58a)

Maquetas estáticas para validar el aspecto de la Fase Q1 antes de programarla (brief UX-23). **No son código de la app.** Los datos son inventados.

- `q1.css`: los tokens y componentes propuestos (el sistema de diseño, `DESIGN.md` §2 bis).
- `q1.js`: genera la tarjeta de quedada para que sea idéntica en todas las pantallas.
- Para verlas, sirve la raíz del repo (así cargan el sprite de iconos y el logo): `python3 -m http.server 8765` y abre `http://127.0.0.1:8765/docs/ai/design/q1/01-tarjeta.html`. Salen en claro u oscuro según el sistema.

| Archivo | Qué enseña | Brief |
|---|---|---|
| `00-sistema.html` | Colores, 4 tamaños de texto, chips y botones | UX-13, UX-14, UX-2 |
| `01-tarjeta.html` | La tarjeta en todas sus variantes y estados | UX-1 a UX-4, A-1 |
| `02-inicio.html` | Inicio con «Próximas cerca de ti» y el feed con tarjetas y «Mañana» | V-1, V-2 |
| `03-inicio-sin-zona.html` | Sin zona: una línea con «Usar mi ubicación» y, sin quedadas cerca, directamente el feed; esqueleto | D-052.12, D-053.2, UX-11 |
| `04-crear-menu.html` | Menú «Crear» con «Repetir la última» | Q-1, Q-5, UX-9 |
| `05`–`07-crear-*.html` | Crear en 3 pasos con vista previa, borrador automático y «Falta elegir el terreno» | Q-2 a Q-4, Q-7, UX-6, UX-7, D-053.4 |
| `08-publicada.html` | Al publicar: la tarjeta y «Compartir por WhatsApp», sin pop-up | UX-8 |
| `09-ficha.html` (y `?voy`) | Ficha antes y después de «Voy»: de la zona al punto exacto, chat y confirmación en el botón | A-1 a A-5, A-8, UX-12, UX-18 |
| `10-ficha-publica.html` | El enlace sin sesión: sin caras y con la zona | V-5, S-2, D-052.4 |
| `11-comunidad.html` | Ficha de comunidad sin pestañas: cabecera breve y una sola lista con próximas quedadas y muro | C-1, V-4, D-053.5 |
| `12-estados-vacios.html` | Estados vacíos de solo texto | D-053.2 |
| `13-vista-previa-whatsapp.html` | La imagen `og:image` de 1200×630 | V-5 |

## Otras maquetas

| Archivo | Qué enseña | Decisión |
|---|---|---|
| [`../t97/perfil.html`](../t97/perfil.html) (`?yo`, `?ajena`, `?privada`) | Perfil desplazable por secciones: Quedadas (asistidas y las que organiza), Comunidades y Publicaciones | D-079, T97 |
