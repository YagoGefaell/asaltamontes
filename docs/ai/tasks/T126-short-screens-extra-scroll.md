# T126 — Pantallas cortas: quitar el desplazamiento sobrante

- **Estado:** pendiente
- **Fase:** Arreglos de interfaz aprobados · 2. Lo de cada semana
- **Depende de:** —
- **Rama sugerida:** `fix/T126-short-screens-extra-scroll`
- **Cierra bugs:** —
- **Tamaño:** S

## Objetivo
Que una pantalla en la que todo cabe no se desplace.

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/08.png`, `css/08.css`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- Aunque todo quepa, 12 de 17 pantallas revisadas se desplazan 68 px: cada pantalla mide el alto completo y, además, se suma el espacio de la barra inferior (`.main-layout--with-nav` en `shared/layouts/MainLayout.css`).
- Los `min-height: 100vh/100dvh` están en el CSS de cada pantalla (`grep -rnE '100d?vh' --include=*.css`).
- `DESIGN-CHECKLIST.md` ya lo prohíbe: «Nada de páginas que se desplacen sin contenido debajo».

## Alcance
### Frontend
- Con barra inferior, el alto mínimo de la pantalla es lo que queda libre encima de ella. En la maqueta:
  ```css
  .main-layout--with-nav > main > * { min-height: calc(100dvh - var(--bottom-nav-height) - var(--space-4)); }
  ```

## Fuera de alcance
- Las pantallas sin barra inferior (formularios, ficha).
- El chat y la bandeja: Mensajes usa `height` con `--vv-height` por el teclado (BUG-147); no romperlo.

## Criterios de aceptación
- [ ] 11 de esas 12 pantallas pasan a 0 px. Notificaciones baja de 68 a 36; si se encuentra el resto del hueco, mejor, pero no es obligatorio.
- [ ] Las pantallas largas se desplazan igual que antes y su último elemento no queda bajo la barra.
- [ ] Las pantallas sin barra inferior no cambian.
- [ ] Comprobado también a 360 × 640 px.
- [ ] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [ ] Textos en español, en femenino, cortos y sin jerga.
- [ ] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- Sin lógica nueva. En la PR, tabla con el desplazamiento sobrante (`scrollHeight - innerHeight`) antes y después de cada pantalla con barra.

## Notas y riesgos
- La lista de las 17 pantallas no viene en el encargo: medir todas las que llevan barra inferior.
- Vigilar la prioridad de los estilos: los `min-height` de cada pantalla pueden ganar a la regla común según el orden de carga.
- La maqueta solo se probó en un navegador con tamaño de móvil: falta verlo en teléfonos de verdad: depende de la altura real de la pantalla.
- No hacer en paralelo con T128: tocan los contenedores de las mismas pantallas.
