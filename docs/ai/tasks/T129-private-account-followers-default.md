# T129 — Cuenta privada: sus quedadas, «Seguidoras» por defecto

- **Estado:** pendiente
- **Fase:** 6 — arreglos aprobados
- **Depende de:** —
- **Rama sugerida:** `feat/T129-private-account-followers-default`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Yago (2026-12-22, a raíz del bug hunt de quedadas, PR #576): «una usuaria con cuenta privada debería poder hacer una quedada que solo vean sus seguidoras», y el valor por defecto debe ser el más restrictivo. Hoy ya se puede elegir «Seguidoras» (T94), pero el valor por defecto es «Todas» aunque la cuenta sea privada. Así, una usuaria privada que no mira el selector publica para todo el mundo y aparece como organizadora.

## Contexto
- `UserProfile.eventVisibility` (T94, D-075/D-076): ajuste de quién ve sus quedadas personales; por defecto `PUBLIC`. Lo cambia `UserService.changeEventVisibility`, que publica `PersonalEventVisibilityChanged` (sus quedadas futuras siguen el cambio, `EventVisibilitySettings`).
- Las cuentas nacen privadas: `UserService` pone `isPublicProfile=false` al registrarse con contraseña y con Google.
- `EventForm.jsx` preselecciona el ajuste (`myEventVisibility`) en una quedada personal; cada quedada puede cambiarlo (D-076).
- Las quedadas de comunidad no cambian: las rige el ajuste de la comunidad.

## Alcance
### Backend
- Al crear la cuenta (contraseña y Google): `eventVisibility = FOLLOWERS`, porque nace privada.
- Al pasar el perfil de público a privado en `editProfile`: si el ajuste es `PUBLIC`, pasa a `FOLLOWERS`. Solo cambia el valor por defecto: **no** publica `PersonalEventVisibilityChanged`, y las quedadas ya creadas siguen como estaban (ver Notas).
- Si en la misma petición también llega `eventVisibility`, manda lo que ella elige.
- Al pasar de privado a público no se toca el ajuste: abrirlo es cosa suya (lo más restrictivo por defecto; luego puede ampliarlo).
### Frontend
- Nada nuevo: el formulario ya preselecciona el ajuste. Comprobar que, con la cuenta privada, el formulario de una quedada personal sale con «Seguidoras» y que Ajustes muestra «Mis seguidoras».
### Infra / BD
- Migración Flyway (`/new-migration`): `event_visibility = 'FOLLOWERS'` en los perfiles privados que tengan `PUBLIC`. Los datos de prod se borran antes del lanzamiento, pero así el -dev y la demo quedan coherentes.

## Fuera de alcance
- Otros valores por defecto (mensajes directos `EVERYONE`, visibilidad de comunidades nuevas): pregunta aparte para Yago.
- Cambiar la visibilidad de quedadas ya creadas.
- Ocultar a la organizadora privada en quedadas públicas: una quedada pública sigue siendo pública (Yago, 2026-12-22).

## Criterios de aceptación
- [ ] Una cuenta nueva (contraseña o Google) tiene «Seguidoras» como ajuste de sus quedadas, y su primera quedada personal sale con «Seguidoras» preseleccionado.
- [ ] Pasar el perfil a privado con el ajuste en «Todas» lo deja en «Seguidoras»; sus quedadas ya creadas no cambian.
- [ ] Pasar el perfil a público no cambia el ajuste.
- [ ] Una usuaria privada puede elegir «Todas» en Ajustes o en una quedada concreta, como hoy.
- [ ] Las quedadas de comunidad no cambian.

## Tests requeridos
- IT de registro (contraseña y Google): perfil con `eventVisibility=FOLLOWERS`.
- IT de `editProfile`: público→privado con `PUBLIC` pasa a `FOLLOWERS` y no toca las quedadas existentes; con `FRIENDS` lo deja; privado→público no lo toca; con `eventVisibility` explícito en la misma petición gana lo elegido.
- Test de la migración en el IT de migraciones existente, si lo hay.

## Notas y riesgos
- **Pregunta para Yago:** al pasar a privada, ¿sus quedadas futuras ya publicadas para «Todas» deberían pasar también a «Seguidoras»? La propuesta es que no: solo cambia el valor por defecto, para no sacar sin aviso a quien ya la veía o iba a apuntarse. Si dice que sí, basta con publicar `PersonalEventVisibilityChanged`; quien ya está apuntada sigue viéndola (T94).
