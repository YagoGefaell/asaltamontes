# T68 — Denunciar en quedadas, perfiles, publicaciones y mensajes

- **Estado:** pendiente
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T62 (⋯ de la ficha)
- **Rama sugerida:** `feat/T68-report-everywhere`
- **Tamaño:** S
- **Brief:** S-1

## Objetivo
Que se pueda denunciar todo lo que ve una usuaria, con motivo, y que llegue al panel.

## Contexto
`reports` (V22) admite `USER/MESSAGE/POST/COMMENT/EVENT/COMMUNITY`; `pages/report/ReportPage.jsx`; `DESIGN.md` («Denunciar» siempre dentro de un ⋯).

## Alcance
- Auditar que el ⋯ con «Denunciar» existe en: ficha de quedada, tarjeta de quedada (⋯ propio no; desde la ficha basta), perfil, publicación, comentario, mensaje (pulsación larga) y aviso del Muro. Añadir donde falte.
- Comprobar que cada denuncia llega al panel con el contexto (`content_snapshot`).

## Criterios de aceptación
- [ ] Se puede denunciar con motivo desde quedada, perfil, publicación y mensaje (S-1), y las denuncias salen en el panel.

## Tests requeridos
- Un test por punto de entrada nuevo.
