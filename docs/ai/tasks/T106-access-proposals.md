# T106 — Crear cuenta: que el aviso de cookies no tape el botón ni los enlaces legales

- **Estado:** pendiente (aviso de cookies aprobado por Yago el 2026-12-21; la casilla legal, A-4, sigue sin OK y queda fuera)
- **Fase:** Arreglos de interfaz aprobados · 1. Lo que ve quien llega
- **Depende de:** T105 (hecha)
- **Rama sugerida:** `fix/T106-cookie-notice-overlap`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17, A-3 de [10-acceso.md](../ui-audit/10-acceso.md) · ![registro](../ui-audit/img/registro.png)

## Objetivo
Que quien se registra pueda ver entero el botón «Crear cuenta» y los enlaces legales aunque no haya cerrado el aviso de cookies.

## Contexto
Aprobado por Yago sobre maquetas el 2026-12-21. Líneas de código de `main` en `07b6bb4c`: compruébalas antes de tocar. Medidas a 390 × 844 px salvo que se diga otra cosa; rutas relativas a `frontend/src/`. Maquetas (consulta opcional, fuera del repo, en el portátil de Yago, carpeta `asaltamontes-ui-redesign/`): `laminas/03.png`, `css/03-b.css`. Sus estilos son orientativos y las clases `maqueta-*` no existen en la app.

- Al abrir, el aviso (738–832 px) tapa entero el botón «Crear cuenta» (753–807 px). Al bajar hasta el final, tapa los enlaces legales.
- Archivos: `features/legal/CookieNotice.jsx`, `features/legal/Legal.css` (`.cookie-notice`, `.has-legal-footer`, `.legal-footer`).
- El aviso fijo abajo es la excepción aprobada de `DESIGN.md` (T29u) y **se mantiene**: esto no la cambia.

## Alcance
### Frontend
- El aviso sigue flotando abajo, más bajo y con este texto: «Solo usamos cookies técnicas. Más información». Se mantienen el enlace y el botón «Entendido».
- Mientras el aviso está visible, la página reserva sitio al final (76 px en la maqueta) para que se vean los enlaces legales.

## Fuera de alcance
- **Descartado por Yago:** meter el aviso dentro de la página.
- **Límite aceptado:** al abrir, el aviso aún tapa 37 de los 54 px del botón. No hay que resolverlo.
- **A-2, decidido (2026-12-17):** no se quita «Confirmar contraseña»; la contraseña se pide dos veces.
- **A-4, sin OK de Yago:** casilla legal en una línea («Acepto los términos y las normas» + enlace a Privacidad). Acorta un texto de consentimiento (T34): no se programa; si Yago lo aprueba, en su propia ficha.

## Criterios de aceptación
- [ ] Al bajar hasta el final se ven enteros el botón y los cuatro enlaces legales, con el aviso abierto.
- [ ] Al cerrar el aviso no queda hueco reservado (la maqueta no cubre este estado): el espacio depende de que el aviso esté visible.
- [ ] Revisadas las demás pantallas de acceso con pie legal, que comparten estos estilos.
- [ ] El aviso sigue sin bloquear nada y no vuelve a salir tras «Entendido» (BUG-95).
- [ ] Sin cambios en el logo, los colores de marca, la barra inferior ni el fondo negro del modo oscuro. Solo componentes, iconos y variables que ya existen.
- [ ] Textos en español, en femenino, cortos y sin jerga.
- [ ] A 390 y 360 px, en claro y en oscuro: zonas táctiles de 44 px, contraste de texto de 4,5 y nada que se salga a lo ancho. Pasa `/ui-review` antes de abrir la PR.

## Tests requeridos
- Aviso de cookies: texto nuevo; el espacio reservado está con el aviso visible y desaparece al cerrarlo.

## Notas y riesgos
- Solo front (no toca el backend de auth, D-012).
- La maqueta solo se probó en un navegador con tamaño de móvil: falta verlo en teléfonos de verdad: depende de la altura real de la pantalla y del teclado.
