# T106 — Acceso: banner de cookies y checkbox legal

- **Estado:** propuesta — necesita OK de Yago (solo A-3 y A-4; A-2 decidido, ver abajo)
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T105
- **Rama sugerida:** `feat/T106-access-proposals`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Reducir ruido en el registro sin perder lo que exige la ley ni el aviso de cookies.

## Hallazgos que cubre
- **A-3 (banner)** — [10-acceso.md](../ui-audit/10-acceso.md) · ![registro](../ui-audit/img/registro.png)
- **A-4** — [10-acceso.md](../ui-audit/10-acceso.md)

## Decisión de Yago (2026-12-17)
**A-2 queda decidido: NO se quita «Confirmar contraseña».** Al crear la cuenta se pide la contraseña dos veces, sin excepción. Esta tarea no toca ese campo. De A-3 y A-4 Yago no ha dicho nada: siguen como propuesta.

## Choque con decisiones previas (necesita OK de Yago, solo A-3 y A-4)
A-3 cambia **la única excepción visual aprobada por Yago** (barra fija del aviso, T29u, DESIGN) y A-4 acorta un texto de consentimiento con implicaciones legales (T34/avisos legales). Alternativa: para A-3 dejar la barra fija y añadir margen inferior al formulario mientras el aviso esté visible; dejar A-4 como está hasta la revisión legal.

**A-3 y A-4 no se programan hasta recibir el OK.**

## Alcance
### Frontend
- **A-3:** el aviso de cookies deja de tapar el final del formulario: resumido en una línea y/o empujando el contenido en vez de fijo.
- **A-4:** checkbox en una línea: «Acepto los términos y las normas» + enlace a Privacidad.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Si se aprueba cada punto: el banner no tapa botones / el checkbox cabe en una línea.
- [ ] El registro mantiene los dos campos de contraseña (contraseña y confirmación).
- [ ] El texto del consentimiento mantiene lo exigido (edad mínima, términos, normas, privacidad) o se confirma con la revisión legal.
- [ ] El aviso de cookies sigue sin bloquear nada ni volver a salir tras «Entendido».
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 formularios y la excepción del aviso de cookies.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de registro y del aviso de cookies actualizados.

## Notas y riesgos
Solo front (no toca el backend de auth, D-012).
