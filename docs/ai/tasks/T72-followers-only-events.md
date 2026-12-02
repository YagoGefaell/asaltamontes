# T72 — Quedada personal «Solo amigas» (seguimiento mutuo)

- **Estado:** pendiente
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T61 (textos de quién la ve)
- **Rama sugerida:** `feat/T72-followers-only-events`
- **Tamaño:** M (una PR; `security-reviewer`)
- **Decisión:** D-057.1, **reajustada por D-059** (2026-12-02): «seguidoras» pasa a «amigas» = seguimiento mutuo

## Objetivo
Que una organizadora pueda hacer una quedada propia, fuera de una comunidad, que solo vean sus amigas (personas con las que se siguen mutuamente). Seguir a un perfil público no requiere aprobación, así que «seguidoras» no protegía (D-059). Es la protección que pide D-056 para las quedadas personales.

## Contexto
- `EventVisibility` es `PUBLIC | COMMUNITY`. V5 tiene `ck_events_visibility CHECK (visibility IN ('PUBLIC','COMMUNITY'))` y `ck_events_community_visibility CHECK (visibility = 'PUBLIC' OR community_id IS NOT NULL)`.
- La regla de quién ve una quedada está **repetida**, y hay que cambiarla en todos los sitios:
  - `EventRepository.canView` (JPQL).
  - `EventService.canView`.
  - `EventSearchRepositoryImpl.predicates` (Criteria; listados, mapa, búsqueda, por organizadora y por comunidad).
  - `EventSearchRepositoryImpl.upcomingNear` (SQL nativo; hoy solo coge públicas en el radio y las de sus comunidades).
  - `EventChatService.requireCanWrite` y el resto de usos de `eventRepository.canView`.
- Seguimiento: `UserFollow` (`follower`, `following`). Los perfiles privados aprueban solicitudes (T23a): comprobar cómo distingue la tabla una solicitud pendiente de un seguimiento aceptado.

## Alcance
### Backend
- `EventVisibility.FRIENDS`. Migración **V50**, o la siguiente libre:
  - recrear `ck_events_visibility` con los tres valores (localizándolo por su definición, BUG-049);
  - cambiar `ck_events_community_visibility` a: `PUBLIC`, o `COMMUNITY` con comunidad, o `FRIENDS` sin comunidad.
- Crear y editar: `FRIENDS` solo sin comunidad (400 si no). Se puede cambiar al editar entre `PUBLIC` y `FRIENDS`; hoy la visibilidad no se edita, decidir en la PR si se permite (propuesta: sí, solo la organizadora).
- **Quién la ve:** la organizadora, las cuentas con seguimiento **mutuo** aceptado con ella (ella las sigue y ellas la siguen; las solicitudes pendientes no cuentan) y quien ya esté en ella (`GOING`, `WAITLIST` o `MAYBE`), en todos los sitios de la lista de arriba. Sigue valiendo lo de siempre: bloqueos (D-022), cuentas que se van (T24c) y borradores.
- `upcoming-near`: las `FRIENDS` de sus amigas entran en la franja igual que las de sus comunidades, sin mirar el radio. Medir la consulta (T59a: 3,5 ms).
- Dejar de seguir: no la saca de una quedada en la que ya está; deja de verla en las listas si no está dentro.
- Contrato de la API.

### Frontend
- Formulario, sin comunidad: «Quién puede verla»: «Todas» / «Solo amigas» (con la línea «Personas a las que sigues y que te siguen»). Con comunidad sigue como hoy.
- Texto de T61 (`whoSeesThePoint`): «Solo tus amigas (os seguís mutuamente) verán la quedada y el punto».
- Ficha: etiqueta «Solo amigas», como la de «Solo miembros».

## Fuera de alcance
Enlace público (T60: una `FRIENDS` no tiene página pública). Aviso a las amigas al publicarla (no se pide; D-057).

## Criterios de aceptación
- [ ] Una quedada `FRIENDS` solo la ven la organizadora, las cuentas con seguimiento **mutuo** aceptado con ella (ella las sigue y ellas la siguen; las solicitudes pendientes no cuentan) y quien ya está dentro, en **todos** los endpoints (detalle, listas, mapa, búsqueda, perfil, franja, chat, `.ics`, apuntarse).
- [ ] Una solicitud de seguimiento pendiente no da acceso.
- [ ] Con comunidad no se puede elegir `FRIENDS` (400).

## Tests requeridos
- Integración por endpoint (parametrizado): seguidora, solicitud pendiente, ajena, apuntada que deja de seguir, bloqueada, organizadora.
- Migración probada con datos.
- Front: el selector solo sale sin comunidad, el texto y la etiqueta.
