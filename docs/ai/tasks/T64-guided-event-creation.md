# T64 — Crear quedada en 3 pasos, «Repetir la última» y «Duplicar»

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T57c, T58a (maqueta validada), T58b, T63; los textos de «quién ve el punto» de T61 (D-056)
- **Rama sugerida:** `feat/T64a-guided-event-form`, `feat/T64b-repeat-duplicate`
- **Tamaño:** L (2 PRs)
- **Brief:** Q-2, Q-3, Q-5, UX-6, UX-7, UX-8. Historia: crear «Escaleras + trote 25 min» en menos de 30 s

## Objetivo
Que una capitana cree una quedada completa en menos de 30 segundos y la comparta por WhatsApp al terminar.

## Contexto
`features/events/components/EventForm.jsx` (con los campos de T57c), `LocationPicker.jsx`, `PlaceAutocomplete.jsx` (Photon, D-024), `TimeZoneSelect.jsx` (D-019), `pages/events/EventEditor.jsx`.

## Alcance
### T64a — Flujo guiado
> **Ajuste (D-074.4):** la **recurrencia no va aquí** (la añade T80b en el paso «Cuándo»). El diseño deja sitio a las etiquetas (T84, paso «Cómo»), a los campos de T87 (sección secundaria) y al aviso de duplicado (T78) para no rediseñar después.
- 3 pasos con una barra por paso, **sin nombres** y tocable (revisión de Yago en #430: no se anuncia lo que se aprende usándolo): **Qué** (título, organizadora: yo o una de mis comunidades, quién la ve; tipo con su explicación) · **Cuándo y dónde** (fecha y hora, duración, punto en mapa con buscador) · **Cómo** (distancia, nivel, terreno, ritmo, plazas, «Nadie se queda atrás»; sección secundaria visible con desnivel, ruta, descripción, enlace de inscripción y punto exacto).
- **Ritmo (D-068, 2026-12-02):** opcional, a la vista en «Cómo», con chips sugeridos según el nivel (p. ej. principiante → 7:00–8:00) y un chip «Sin ritmo fijo»; relleno con el de su última quedada; sin avisos al publicar, solo la pista «Ayuda a que sepan si encajan». Plazas vacías = sin límite.
- **Sin vista previa mientras se rellena** (Yago, #430: redundante). La tarjeta se ve una vez, al publicar, en el panel «Publicada» con compartir. «Siguiente» (sin decir a qué paso) / «Publicar» fijos abajo; sin la nota «Si sales, se guarda como borrador» (el borrador automático sigue).
- Selección con chips, selectores y deslizadores, no texto libre (UX-7). Valores por defecto: su comunidad (la única o la última usada), la franja horaria de su última quedada y el último punto usado.
- El mapa se centra en su zona (T59a) o en la de la comunidad elegida (Q-3); nunca en todo el país.
- «Publicar» dice qué falta (Q-4) y salta al paso correspondiente. Sin botón de borrador: al salir con algo escrito se guarda sola (D-053.4).
- Al publicar se entra en la quedada, que la primera vez muestra arriba la tarjeta final y **«Compartir por WhatsApp»** destacado (UX-8; sin pop-up, D-052 interpretaciones).
- La edición usa el mismo formulario (todos los pasos navegables).
#### Cómo quedó T64a (`feat/T64a-guided-event-form`, solo frontend)
- `EventForm` en 3 pasos con barras tocables de 44 px (crear y editar), con el botón de avanzar o publicar fijo abajo.
- Crear (y un borrador): «Siguiente: dónde/cómo» valida el paso y «Publicar» va en el último; si falta algo, lleva al paso y al campo. Editar una publicada: «Guardar cambios» en todos los pasos.
- Día y hora en dos campos (`startsAt` puede quedar a medias: «Falta la hora»). Distancia y plazas con `shared/ui/NumberStepper` (plazas vacías = «Sin límite»). Nivel y terreno con su icono. Ritmo: un chip por nivel (principiante 7:00–8:00, medio 6:00–7:00, avanzado 5:00–6:00; los tres si es «Todos» o aún no hay nivel), «Sin ritmo fijo» y «Otro» (los dos selectores de antes).
- **Valores por defecto** (`defaultValues`): su última quedada, leída del servidor (`GET /api/users/{yo}/events`: la última empezada en 90 días o, sin ella, la próxima; después su ficha). De ella: comunidad (y firma solo si sigue siendo capitana), mismo día de la semana y hora la próxima vez, duración, punto y ritmo. Sin última quedada: su única comunidad. Solo rellena lo que ella no ha tocado y no pisa la comunidad de `?community=`.
- **Mapa** (Q-3): la zona de la comunidad elegida (su ciudad localizada con Photon), su zona guardada (`homeZone`) o la ciudad del perfil, y si no, el último punto. Sin ninguna referencia no se pinta el mapa de España: «Busca el sitio o usa tu ubicación para ver el mapa». Chip «Último: …» si el punto actual no es el último.
- Al publicar se entra en la ficha con `state.published`: arriba, «Publicada», la tarjeta final, «Compartir por WhatsApp» (`wa.me`, enlace público si la quedada es pública) y «Copiar enlace». Solo esa vez: la marca se quita del historial.
- Fuera: el interruptor «Punto exacto» de la maqueta (D-056 lo dejó sin sentido) y la recurrencia (T80b).

### T64b — «Repetir la última» y «Duplicar»
- En el menú «+ Crear» y en la ficha (⋯ de la organizadora): copian todo menos fecha y estado; «Repetir la última» propone la misma franja la semana siguiente.
#### Cómo quedó T64b (`feat/T64b-repeat-duplicate`, solo frontend)
- **«+ Crear»:** «Repetir la última» justo debajo de «Quedada», con el título de su última quedada en una línea (la misma que usa T64a: `getMyLastEventRequest`, leída al abrir la hoja). Sin última quedada, no sale.
- **Ficha:** «Duplicar» en el ⋯ de la organizadora, también en una pasada, cancelada o borrador.
- Las dos abren el formulario de crear (`/events/new?repeat=<id>` · `?duplicate=<id>`) ya relleno con todo menos fecha y estado (`copyValues`), en el paso «Cuándo y dónde» y con «Publicar» desde cualquier paso: completa, se publica con un toque; si falta algo, «Publicar» lleva a ello y, al salir, el borrador se guarda solo (D-053.4) en cuanto tiene fecha.
- «Repetir la última» propone la misma franja la próxima semana (después de hoy y de la copiada). «Duplicar» deja la hora y el día por elegir.
- La comunidad se mantiene si aún puede organizar en ella, y firmada solo si sigue siendo capitana (D-054); si no, queda como suya (y una visibilidad «Solo miembros» elegida vuelve al ajuste). Una quedada antigua sin duración pasa su duración desde la hora de fin.

## Criterios de aceptación
- [ ] Crear una quedada típica con valores por defecto se hace en menos de 30 s (medido en la prueba UX-24).
- [ ] Al publicar, la tarjeta del panel «Publicada» es la de la quedada real.
- [ ] El mapa nunca abre mostrando todo el país.
- [ ] Repetir y duplicar crean un borrador o publican con un toque, según estén completos.

## Tests requeridos
- Navegación entre pasos; qué falta; valores por defecto; duplicar. `/ui-review`.
