# BUG-98 — La etiqueta de muchos campos no está asociada a su campo

- **Estado:** resuelto (PR `fix/BUG-99-98-a11y`)
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/shared
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-03, al automatizar el login con Playwright (`getByLabel('Nombre de usuaria')` no encuentra el campo)

## Dónde
`frontend/src/shared/forms/Input.jsx:55` (`<label htmlFor={props.id}>`). 21 de los 47 `Input` con `label` no pasan `id`: `EventForm` (8), `RegisterForm` (5), `EditProfile` (4), `LoginForm` (2), `PlaceAutocomplete` (1) y `TimeZoneSelect` (1).

## Qué pasa
Sin `id`, el `<label>` no está asociado al campo:
- Los lectores de pantalla no anuncian el nombre del campo.
- Tocar la etiqueta no lleva el foco al campo, y en móvil eso se nota.
- Los tests y la automatización no pueden encontrar el campo por su etiqueta.

## Cómo reproducir
En `/login`, tocar «Nombre de usuaria»: el campo no recibe el foco. Test: `screen.getByLabelText('Nombre de usuaria')` falla al renderizar `LoginForm`.

## Arreglo propuesto
En `Input`, `const autoId = useId()` y usar `props.id ?? autoId` para el campo, el `htmlFor` y el `aria-describedby` del error, si lo hay. Así se arregla en todos los formularios a la vez, sin tocarlos uno a uno. Test: cada formulario se puede rellenar con `getByLabelText`.
