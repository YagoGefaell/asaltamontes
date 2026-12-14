# T68 — Denunciar en quedadas, perfiles, publicaciones y mensajes

- **Estado:** hecho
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

## Auditoría (2026-12-11)
| Punto de entrada | Estado antes de T68 |
|---|---|
| Ficha de quedada | ya existía (⋯ de la cabecera, `EVENT`) |
| Perfil | ya existía (⋯ del perfil, `USER`) |
| Publicación y aviso del Muro | ya existía (⋯ de `PostCard`, `POST`; el Muro usa la misma tarjeta) |
| Comentario | ya existía (⋯ del comentario, `COMMENT`) |
| Ficha de comunidad | ya existía (`ReportMenu`, `COMMUNITY`) |
| Mensaje del chat | **faltaba** en el front (el backend ya lo aceptaba con `content_snapshot`): «Denunciar» en el menú de la pulsación larga, solo en mensajes de otra que no son del sistema |

El panel ya mostraba el tipo «Mensaje» y su acción («Se borrará el mensaje»); `ReportIT` ya cubre la denuncia de mensajes y su `content_snapshot`. Sin cambios de backend ni migración.

## Criterios de aceptación
- [x] Se puede denunciar con motivo desde quedada, perfil, publicación y mensaje (S-1), y las denuncias salen en el panel.

## Tests requeridos
- Un test por punto de entrada nuevo.
