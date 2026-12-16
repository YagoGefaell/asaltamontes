# T101 — «Primeros pasos» con la foto y la presentación del perfil

- **Estado:** hecho (pendiente del OK de Yago a las preguntas: se aplicaron las propuestas por defecto)
- **Fase:** B · **Área:** onboarding · **Prioridad:** media-alta · **Tipo:** mejora
- **Origen:** petición de Yago (2026-12-16): «logros iniciales al crear la cuenta, como LinkedIn: ponte una foto, apúntate a la primera quedada, únete a una comunidad…, con recomendaciones, para que no haya usuarias con el perfil completamente vacío»
- **Decisiones:** D-069 (tarjeta «Primeros pasos»), D-053.2–3 (sin ilustraciones ni ventanas emergentes), D-079 (perfil por secciones; Logros, sección aparte en Q3), D-055 (la zona es privada)
- **Depende de:** T86a (hecha: tarjeta, `GET/DELETE /api/users/me/first-steps`, V57) · T97 (hecha: perfil por secciones)
- **Paralelizable con:** T70, T68, T87 (no tocan la tarjeta ni Editar perfil)
- **Rama sugerida:** `feat/T101-profile-starter-goals`
- **Tamaño:** M (una PR: backend pequeño + tarjeta + Editar perfil). Si Yago pide cerrar por separado (pregunta 2), se parte en T101a (backend, migración) y T101b (front)

## Objetivo
Que ninguna usuaria nueva se quede con el perfil vacío (sin foto ni presentación), sin inventar otra tarjeta: se amplía la de T86a con dos pasos de perfil, cada uno con su atajo directo al campo, y un contador «n de N». La activación (apuntarse a una quedada, puerta B) sigue siendo el paso que importa; los de perfil son rápidos y hacen que la cuenta parezca de alguien real cuando otras la miran antes de quedar.

## Contexto
- **Backend:**
  - `user/service/FirstStepsService.java`: `visible` = no cerrada, no ha hecho los 3 pasos y es nueva (sin quedada o cuenta de < 30 días).
  - `user/repository/UserProfileRepository.findFirstSteps` (consulta nativa, una sola) → `FirstStepsRow` → `user/dto/FirstStepsDto(visible, zone, community, event)`.
  - `user_profiles.first_steps_dismissed_at` (V57).
  - Campos del perfil que ya existen y edita «Editar perfil» (`UserUpdateDto`): `fullName`, `username`, `bio` (500), `city`/zona, `profilePictureUrl` + `avatarMediaId`. El alta con Google copia la foto de Google en `profile_picture_url` (`UserService`), así que esas cuentas ya tienen el paso de la foto hecho.
  - **No existen** nivel, ritmo, terreno ni objetivo en el perfil: `running_level` está en la BD sin uso (D-045, D-052.2 lo deja opcional pero nadie lo ha llevado a la API) y P-1 del brief quedó fuera de T97.
- **Frontend:**
  - `features/users/components/FirstStepsCard.jsx` (3 filas: zona con «Usar mi ubicación», comunidad, quedada) y `ProfileFirstSteps.jsx`, que solo pide comunidades y quedadas si la tarjeta sale.
  - `features/users/hooks/useFirstSteps.js` (`markZone`, `dismiss`).
  - `pages/profile/Profile.jsx`: la tarjeta va bajo «Editar perfil» y encima de las secciones Quedadas · Comunidades · Publicaciones (T97). **No se mueve.**
  - `pages/settings/EditProfile.jsx` (`/settings/profile`): `AvatarUploader`, Nombre, Nombre de usuaria, Biografía, Tu zona; al guardar vuelve a `/me`.

## Alcance
### Backend
- `FirstStepsDto` gana dos booleanos: `photo` y `bio`. Se calculan en la misma consulta, sin columnas nuevas:
  - `photo`: `avatar_media_id IS NOT NULL OR NULLIF(btrim(profile_picture_url), '') IS NOT NULL`;
  - `bio`: `NULLIF(btrim(bio), '') IS NOT NULL`.
- `visible` (propuesta, pregunta 1): no cerrada, **no ha hecho los 5** y es nueva (la misma regla de «nueva» de hoy). Así, una usuaria con sus 3 pasos de actividad pero sin foto sigue viendo la tarjeta mientras sea nueva, y una veterana nunca la ve.
- Sin endpoint nuevo ni migración (salvo que la respuesta a la pregunta 2 sea cerrar por separado).

### Frontend
- **La misma tarjeta «Primeros pasos»**, cinco filas de una línea, en este orden (de lo más rápido a lo que pide salir de casa):
  1. **«Pon tu foto ›»** → `/settings/profile?campo=foto`.
  2. **«Preséntate en una línea ›»** → `/settings/profile?campo=bio`.
  3. «Pon tu zona · Usar mi ubicación» (igual que hoy).
  4. «Únete a <su comunidad> ›» (igual que hoy).
  5. «Apúntate a una quedada ›» (igual que hoy).
  - Hechos: ✓ y texto en gris, sin acción, como hoy. Sin explicaciones ni subtítulos (textos de una línea; lo que hace cada paso se aprende haciéndolo).
- **Contador «2 de 5»** a la derecha del título, en gris, 14 px, con `aria-label` («2 de 5 hechos»). Nada de porcentaje, barra de progreso, puntos, confeti ni aviso al terminar: al completar todo, la tarjeta simplemente desaparece (D-069). Se descarta llamarlo «logros» o «perfil completo»: «Logros» es la sección de Q3 (D-079.4, L-1) y premia constancia, no rellenar campos.
- **Editar perfil con el campo enfocado** (`?campo=foto|bio`; un valor desconocido se ignora):
  - `bio`: el textarea de Biografía recibe el foco y queda a la vista (`scrollIntoView`), con el cursor al final.
  - `foto`: el foco va al botón de `AvatarUploader` (no se abre el selector de archivos solo: iOS lo bloquea sin un toque), con el mismo resalte de foco de siempre.
  - Al guardar se vuelve a `/me` como hoy; la tarjeta vuelve a pedir el estado y el paso aparece hecho.
- Placeholder de Biografía, si no lo tiene ya, con un ejemplo corto en el tono de la guía («Corro por el monte los domingos»). Revisar con Yago en la PR.
- `DESIGN.md`: actualizar la línea de «Primeros pasos» (cinco filas y el contador).

## Fuera de alcance
- Nivel, ritmo, terreno u objetivo como pasos: no existen en el perfil (P-1 del brief, fuera de T97). Si Yago los quiere, ficha aparte y después se añaden aquí (pregunta 3).
- «Sigue a alguien» y «Publica algo»: el feed y las seguidoras tienen menos protagonismo (P10, D-079.5) y no mueven la activación. Pregunta 4.
- Logros de verdad (Q3, L-1), rachas (D-071.1), insignias o puntos.
- Recordatorios por notificación o correo para completar el perfil.
- Cambiar el sitio de la tarjeta o quién la ve fuera de su propio perfil (nadie más la ve).

## Criterios de aceptación
- [ ] Una cuenta nueva sin foto ni presentación ve 5 filas y «0 de 5»; con alta de Google (foto copiada), la foto ya sale hecha.
- [ ] «Pon tu foto» y «Preséntate en una línea» abren Editar perfil con ese campo enfocado y a la vista; al guardar y volver al perfil, el paso sale con ✓ y el contador sube.
- [ ] Una biografía de solo espacios no cuenta como hecha.
- [ ] `visible` sigue la regla elegida en la pregunta 1; cerrar la tarjeta la cierra en todos sus dispositivos, como hoy.
- [ ] Ningún texto de más de una línea a 360 px; sin ilustraciones, barras, porcentajes ni ventanas emergentes (D-053).
- [ ] La tarjeta sigue bajo «Editar perfil» y encima de Quedadas; no aparece en perfiles ajenos.

## Tests requeridos
- **Backend** (Testcontainers): `FirstStepsService`/controlador: `photo` con `avatar_media_id`, con solo `profile_picture_url` (Google) y con cadena vacía; `bio` con texto, vacía y solo espacios; `visible` con los 3 pasos de actividad hechos y sin foto (según la pregunta 1).
- **Frontend:** `FirstStepsCard.test.jsx` (5 filas, enlaces con `?campo=`, hechos sin acción, contador y su `aria-label`); `EditProfile.test.jsx` (foco en Biografía con `?campo=bio`, en el botón de foto con `?campo=foto`, valor desconocido sin efecto).
- `/ui-review /me` (cuenta nueva, a medias y con todo menos un paso) y `/settings/profile?campo=bio`, a 390 y 360 px, claro y oscuro.

## Preguntas abiertas para Yago
1. **¿Los pasos de perfil cuentan para `visible`?** Propuesta: sí, los 5, pero solo mientras la cuenta sea «nueva» (regla de T86a). Alternativa: solo cuentan los 3 de actividad y los de perfil salen mientras la tarjeta ya se vea por ellos.
2. **¿Se cierra por separado?** Propuesta: no, una sola ✕ para toda la tarjeta (más simple y sin migración). Cerrar solo la parte del perfil pediría otra columna y dos ✕ en la misma tarjeta.
3. ¿Quieres un paso de nivel o terreno favorito? Hoy no existen en el perfil; harían falta campo, API y Editar perfil (otra ficha).
4. ¿Un sexto paso «Sigue a alguien» (con la primera sugerida de `getRecommendedUsersRequest`)? Propuesta: no, por P10 y D-079.5.
5. Orden: ¿perfil primero (rápido, como pediste) o la quedada primero (lo que mide la puerta B)? Propuesta: perfil primero; la quedada queda la última pero es la que más tarda en hacerse.

## Notas y riesgos
- Las usuarias de T86a que ya completaron los 3 pasos y no tienen foto volverán a ver la tarjeta si siguen siendo «nuevas» (< 30 días). Es lo que se busca, pero conviene decirlo en la PR.
- La foto copiada de Google puede caducar o ser genérica; se da por buena (no se comprueba el contenido).
- `focus()` sin toque en iOS no abre el teclado en todos los casos: basta con que el campo quede a la vista y enfocado.
