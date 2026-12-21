# T125 — Crear y editar quedada: el botón siempre en el mismo sitio

- **Estado:** pendiente
- **Fase:** Arreglos de interfaz aprobados · 2. Lo de cada semana
- **Depende de:** —
- **Rama sugerida:** `fix/T125-event-form-fixed-actions`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Que «Siguiente», «Publicar» y «Guardar cambios» no salten de sitio entre pasos, y que el punto de encuentro no se enseñe con coordenadas.

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/05.png`, `css/05.css`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- El borde superior del botón está a 628 px en el primer paso; a 778 en el segundo y el tercero, que suben a 730 al llegar al final; y a 540 al editar.
- El punto de encuentro se muestra así: «42.87700, -8.55300» (`features/events/components/EventForm.jsx:463`).
- `DESIGN.md` ya pide `StepActions` fijo abajo en todo formulario por pasos (Yago, PR 454). Crear comunidad lo cumple y es el modelo: `pages/communities/CommunityCreate.css` (`.community-creator-form > .step-actions`, con el formulario llenando la pantalla).
- En `EventForm.css`, `.event-form` tiene relleno inferior (`--space-6`) y no llena el alto.

## Alcance
### Frontend
- «Siguiente», «Publicar» y «Guardar cambios» quedan siempre abajo, a 778 px, igual que en Crear comunidad.
- En lugar de las coordenadas: «Punto marcado en el mapa». «Quitar punto» se mantiene.

## Fuera de alcance
- Los pasos, los campos y las reglas de publicación.
- El ancho en ordenador: [T128](T128-desktop-central-column.md).

## Criterios de aceptación
- [ ] El botón está a la misma altura en los tres pasos y al editar, tanto arriba como al final del desplazamiento.
- [ ] A 360 × 664 px ningún campo queda tapado al llegar al final.
- [ ] No queda un hueco vacío debajo del botón.
- [ ] No se ven coordenadas en el formulario.
- [ ] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [ ] Textos en español, en femenino, cortos y sin jerga.
- [ ] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- `eventForm.components.test.jsx`: «Punto marcado en el mapa» con punto, y «Quitar punto» lo quita. La altura se comprueba con las capturas de `/ui-review`.

## Notas y riesgos
- La maqueta solo se probó en un navegador con tamaño de móvil: falta verlo en teléfonos de verdad, con la barra del navegador y el teclado abierto.
- La maqueta resta 56 px de cabecera a mano (`100dvh - 56px - env(safe-area-inset-top)`): mejor el reparto con flex de Crear comunidad.
