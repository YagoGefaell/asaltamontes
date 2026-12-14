# T65 — Ficha de comunidad, Muro y chat de comunidad archivado

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T58a (maqueta validada), T58b
- **Rama sugerida:** `feat/T65a-community-page`, `feat/T65b-community-wall`, `feat/T65c-archive-community-chat`
- **Tamaño:** L (3 PRs)
- **Brief:** C-1, C-2, V-4, §7.3 (chat de comunidad, pestaña Publicaciones). Decisiones: D-052.6, .7, D-032, D-033

## Objetivo
Que la ficha de una comunidad diga de un vistazo cuándo quedan y lleve a la próxima quedada, y que deje de haber tres canales vacíos.

## Contexto
`pages/communities/CommunityProfileDetail.jsx`, `CommunityProfileTabs.jsx` (Publicaciones · Quedadas · Miembros), `features/communities/components/CommunityChatButton.jsx`. Chat de comunidad: `conversations.managed_by = 'COMMUNITY'` (V15), `communities.chat_enabled`, modo de escritura (T37, D-033). Publicaciones firmadas por la comunidad (D-032, T38). `community_activity_stats.events_30d` (V28).

## Alcance
### T65a — Ficha (C-1, V-4)
> **Ajuste (D-074.4):** «distintivo de verificada» → **«Oficial Asaltamontes»** (T75); «ciudad» → **zona** (T82, cuando exista); enlace «Cómo se designan las coordinadoras» (T76) y «Cifras de la comunidad» para coordinadoras (T69c). En «Fuera de alcance», C-4/C-5 pasan a T82.
- Orden: **próxima quedada** con «Voy» (tarjeta) → ciudad (la zona en mapa llega con C-5) → días habituales y niveles **si existen** (Fase 2) → capitanas → distintivo de verificada → «N quedadas en los últimos 30 días».
- Comprobar que `events_30d` cuenta solo quedadas publicadas, no borradores ni canceladas.
- Sin próxima quedada: estado vacío con acción («¿Organizas la próxima?», solo si es miembro).
- En la interfaz, la propietaria y las moderadoras se llaman **capitanas**. El código no se renombra.
- **Hecho (T65a):** bajo la cabecera (nombre, descripción y Unirse/Miembro), «Próxima quedada» con la `EventCard` (la primera de `GET /api/communities/{slug}/events`, que ya aplica visibilidad, bloqueos y expulsiones; solo publicadas) o «No hay ninguna a la vista.» con «¿Organizas la próxima?» para miembros; después ciudad, capitanas (propietaria primero; en una comunidad privada solo las ven sus miembros, como la lista de miembros, BUG-066), «Verificada por Asaltamontes» (el ✓ de D-077) y «N quedadas en los últimos 30 días» (solo si N > 0). `events_30d` (V28) no sirve para esto: cuenta las publicadas (sin borradores ni canceladas) en una ventana de ±30 días para las recomendaciones; la ficha cuenta en vivo las publicadas que empezaron en los últimos 30 días (`eventsLast30Days`, índice `idx_events_community_starts_at`; las de «solo miembros» solo cuentan para sus miembros, y una expulsada no ve capitanas ni recuento, D-078). Zona (T82), enlace de coordinadoras (T76) y cifras (T69c) quedan para cuando estén en `main`. «Eres la propietaria» pasa a «Eres capitana».
### T65b — Una sola lista: próximas quedadas y muro, sin pestañas (D-053.5, sustituye a C-2)
- **Muro**: avisos firmados por la comunidad, que **solo publican las capitanas** (D-052.7; el backend lo exige), más las tarjetas de sus quedadas publicadas, en orden cronológico. Los álbumes llegan en la Fase 2 (D-3).
- Las publicaciones de comunidad que ya existen se quedan en el Muro (no se migra nada). Las escritas por miembros que no son capitanas siguen visibles; solo se cierra la creación de nuevas.
- **Sin pestañas ni filtros**: debajo de la cabecera, las próximas quedadas por fecha y después el muro por recencia, en la misma lista. Las miembros se abren tocando «N miembros» en la cabecera. Fuera las pestañas actuales (Publicaciones · Quedadas · Miembros).
- **Hecho (T65b):** bajo «Próxima quedada» y los datos de T65a, una sola lista (`CommunityFeed`): el resto de próximas quedadas por fecha (la primera ya está arriba y no se repite) y, cuando no quedan más, el muro: publicaciones y quedadas pasadas mezcladas por recencia (publicación por `createdAt`, quedada por `startsAt`). Las quedadas pasadas salen de `GET /api/communities/{slug}/events/past` (nuevo: publicadas ya terminadas, la más reciente primero, mismas reglas de visibilidad que las próximas; una expulsada no ve ninguna, D-078) y se mezclan en el cliente con `GET /api/communities/{slug}/posts` (`createWallFetcher`, cursor opaco de ambas fuentes). Quien no es miembro de una privada no ve muro. Muro vacío: nada para miembros y visitantes; «Aún no hay publicaciones. Publica la primera» para capitanas. «Miembros» de la cabecera abre `/communities/{slug}/members` (pantalla propia, como Seguidoras); el contador de Quedadas deja de ser botón. Que solo publiquen las capitanas ya lo exigía el backend desde D-025 (`PostService.create`, `403`); T65b añade el test de que una publicación antigua de una miembro sin cargo sigue en el muro y ella no puede escribir otra.
- **Revisión de Yago (PR 456):** sin próxima quedada no sale nada (fuera «No hay ninguna a la vista.» y «¿Organizas la próxima?»). Las capitanas suben a la cabecera, encima de Unirse/Miembro: dos avatares superpuestos y «Capitanas: X, Y y N más» (una sola enlaza a su perfil; varias, a la pantalla de miembros). Las quedadas pasadas salen del muro y ocupan el sitio de «N quedadas en los últimos 30 días»: tira «Últimas quedadas» con scroll horizontal de tarjetas compactas (`CommunityPastEvents`, `GET …/events/past` por páginas; mismos permisos: quien no es miembro de una privada no la ve). El muro queda solo con publicaciones (fuera `createWallFetcher`), y `eventsLast30Days` sale de `GET /api/communities/{slug}` (nadie más lo usaba). Segunda vuelta: la tira pasa a llamarse «Últimas quedadas». Tercera vuelta: la ciudad va debajo de la descripción (`CommunityLocation`), fuera la línea «Verificada por Asaltamontes» (basta el sello junto al nombre) y «Últimas quedadas» pasa a etiqueta pequeña discreta, sin negrita. Cuarta vuelta: ajustes con engranaje (`FiSettings`, también en el perfil propio) y una sola quedada pasada ocupa todo el ancho.
### T65c — Chat de comunidad archivado en solo lectura (D-052.6)
- Migración: todos los chats `COMMUNITY` pasan a archivados (`conversations.archived_at`). Se pueden leer, nadie escribe y no salen en la bandeja ni cuentan en no leídos ni push.
- Fuera el botón de chat de la ficha y el ajuste `chat_enabled`; el mensaje histórico sigue accesible desde Ajustes de la comunidad → «Chat archivado».
- El modo de escritura de T37 deja de aplicarse a comunidades (se mantiene en grupo y quedada).
- Ya no se crean chats de comunidad nuevos ni se añaden participantes al unirse.
- **Hecho (T65c, V54):** `conversations.archived_at` + `CHECK` que impide un chat de comunidad sin archivar. Fuera de la bandeja, de `unreadChats`, del globo del icono y de la pestaña Comunidades (ya no lleva vista previa ni botón de chat; el orden por defecto pasa a ser la fecha de unión). Enviar → `403`, cambiar el modo → `409`. `chatEnabled` se ignora si llega (la columna queda sin uso). Salir o ser expulsada saca del chat; volver no lo devuelve. La moderación sigue pudiendo borrar mensajes. «Chat archivado» en Ajustes para quien sigue en él y tiene mensajes que leer (también miembros sin cargo: para ellas Ajustes solo muestra esa fila).

## Fuera de alcance
Zona en mapa, días habituales, niveles y formulario de creación (C-4, C-5, Fase 2), álbumes (Fase 2), fusión (T66).

## Criterios de aceptación
- [x] La ficha muestra la próxima quedada como primer elemento (V-4) y el orden de C-1.
- [x] Sin pestañas: próximas quedadas y muro en una lista; miembros desde la cabecera; solo las capitanas publican avisos (comprobado en el backend).
- [x] Ningún chat de comunidad admite mensajes nuevos ni aparece en la bandeja; su historial se puede leer.
- [x] La migración se prueba sobre una BD con chats de comunidad con mensajes.

## Tests requeridos
- Integración: publicar aviso como miembro (`403`) y como capitana; escribir en un chat archivado (`403`); bandeja sin chats archivados; `events_30d`.
- Frontend: ficha, pestañas, estado vacío. `/ui-review`.

## Notas y riesgos
- Cambia permisos de publicación y de chat: `security-reviewer` en T65b y T65c.
