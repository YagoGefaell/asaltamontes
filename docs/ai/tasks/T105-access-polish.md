# T105 — Acceso y registro: textos en frase, sin placeholders engañosos

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T105-access-polish`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Primera impresión limpia: etiquetas y botones como pide DESIGN y campos que no parecen rellenos.

## Hallazgos que cubre
- **A-1** — [10-acceso.md](../ui-audit/10-acceso.md) · ![acceso](../ui-audit/img/acceso.png) ![registro](../ui-audit/img/registro.png)
- **A-2 (placeholders)** — [10-acceso.md](../ui-audit/10-acceso.md)
- **A-3 («o» huérfano)** — [10-acceso.md](../ui-audit/10-acceso.md)

## Alcance
### Frontend
- Etiquetas y botones en frase: «Iniciar sesión», «Crear cuenta», «Nombre completo», «Confirmar contraseña» (DESIGN: sin mayúsculas en botones y etiquetas).
- Quitar el placeholder `••••••••••` de los campos de contraseña (o una pista corta con la política real si se necesita). Se **mantienen** los dos campos.
- Revisar `login-divider` en `Access.jsx`, `Login.jsx` y `Register.jsx`: si tras la «o» no hay alternativa visible, quitar el separador.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Ningún botón ni etiqueta del acceso/registro está en Title Case.
- [ ] Los campos de contraseña vacíos no muestran puntos.
- [ ] Sin separador «o» huérfano en `/access`, login ni registro.
- [ ] Sin cambios en validaciones ni en el contrato de auth (D-012).
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 formularios y acceso.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Actualizar `Login.test`, `Register.test`, `GoogleSignup.test` (textos); sin tests nuevos de lógica.

## Notas y riesgos
Solo textos y marcado. El resto de A-2 (quitar «Confirmar contraseña»), A-3 (banner) y A-4 (checkbox legal) va en T106.
