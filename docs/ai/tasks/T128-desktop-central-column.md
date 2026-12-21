# T128 — Ordenador: la misma columna central en todas las pantallas

- **Estado:** pendiente
- **Fase:** Arreglos de interfaz aprobados · 3. Lo ocasional
- **Depende de:** — (mejor después de T124, T125 y T126: tocan los mismos contenedores)
- **Rama sugerida:** `fix/T128-desktop-central-column`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Que en ordenador todas las pantallas usen la columna central que ya tienen Inicio, Comunidades y Perfil.

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/09.png` y `09-extra.png`, `css/09.css`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- En una ventana de 1440 px, el contenido de estas pantallas ocupa unos 1400 px. `DESIGN.md` (principio 1, «Móvil primero») pide una columna central de 600 px como máximo.
- Clases: `.search-page` (`pages/search/Search.css`), `.explore-viewer` (`pages/search/ExploreViewer.css`), `.events-page` (`pages/events/Events.css`), `.event-detail` (`pages/events/EventDetail.css`) y `.community-creator-page` (`pages/communities/CommunityCreate.css`).

## Alcance
### Frontend
- Ancho máximo de 600 px y centrado, cabecera incluida, en: Buscar, publicaciones de Explorar, Quedadas (calendario y mapa), ficha, crear y editar quedada, y Crear comunidad. En la maqueta:
  ```css
  .search-page, .explore-viewer, .events-page, .event-detail, .community-creator-page { width: 100%; max-width: 600px; margin-inline: auto; }
  ```

## Fuera de alcance
- Aprovechar el ancho del ordenador (varias columnas, paneles).
- Administración y Mensajes.

## Criterios de aceptación
- [ ] A 1440 px ninguna de esas pantallas pasa de 600 px de ancho.
- [ ] El mapa se dibuja bien en su nuevo tamaño, sin zonas grises.
- [ ] A 390 px no cambia nada.
- [ ] Editar quedada comprobada a la vista (se midió, pero sin captura del cambio).
- [ ] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [ ] Textos en español, en femenino, cortos y sin jerga.
- [ ] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- Sin lógica nueva. En la PR, capturas a 1440 px de cada pantalla además de las de móvil.

## Notas y riesgos
- Comprobar que los elementos fijos (barra de acción de la ficha, `StepActions`) quedan alineados con la columna.
- No hacer en paralelo con T124, T126 ni T127.
