# T69 — Medición propia, métricas en el panel y política de privacidad

- **Estado:** pendiente
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T57b (publicar), T62a (asistencia). T69b se puede hacer en paralelo a T69a
- **Rama sugerida:** `feat/T69a-product-events`, `docs/T69b-privacy-policy-analytics`, `feat/T69c-admin-metrics`
- **Tamaño:** L (3 PRs)
- **Brief:** §9 (métricas y eventos), V-6. Decisiones: D-052.9, .13, D-028, D-043

## Objetivo
Saber si el ciclo funciona (criterio de salida de la Fase 1) sin mandar datos a terceros.

## Alcance
### T69a — Backend: eventos de producto
- Tabla `product_events` (`id`, `name`, `user_id` nullable, `event_id`/`community_id` nullable, `props jsonb` pequeño y con lista blanca por evento, `created_at`), particionable por mes más adelante. Retención: 13 meses (propuesta; se confirma en la PR) y borrado con la cuenta.
- Se escriben desde el backend con eventos de dominio (D-001), sin bloquear la operación (asíncrono o en la misma transacción, lo que sea más simple y medible).
- Eventos de la Fase 1: `quedada_publicada` (organizadora usuaria/comunidad, tipo, opcionales rellenados), `quedada_vista` (origen), `asistencia_cambiada` (estado, origen), `enlace_quedada_compartido`, `enlace_quedada_abierto` (con o sin sesión), `registro_desde_enlace`, `comunidad_unida`, `reporte_creado`. El resto, con sus funcionalidades.
- El **origen** (Inicio, feed, mapa, notificación, enlace, comunidad, perfil) lo manda el frontend como parámetro en la petición que ya hace (ver, apuntarse); nada de un endpoint genérico de seguimiento que acepte cualquier cosa.
- Sin IP, sin user-agent, sin texto libre.
### T69b — Política de privacidad
- Actualizar el texto legal (`features/legal/legalDocuments.js`) con la medición propia, la zona aproximada (T59a) y el enlace público (T60). Lo valida Yago (textos de la asociación, BUG-93).
- «Usar mi ubicación» de Inicio (T59b) manda a Photon (Komoot) la posición **redondeada a 2 decimales (~1 km)** para saber la ciudad; a Asaltamontes solo llega la ciudad y su centro. Añadirlo a la línea de Photon de «Terceros».
### T69c — Métricas en el panel
- Pantalla «Métricas» en el panel, en números absolutos (brief §4): mujeres distintas que van a una quedada por semana (hasta tener «¿Fuiste?», con `GOING` al empezar), quedadas publicadas por semana y cuántas con 3 o más, apuntadas por origen, registros desde enlace, comunidades con 2 o más quedadas al mes.
- **V-6:** marca manual «Duplica una quedada» en el ⋯ de una publicación (solo ADMIN) y su contador semanal (D-052.13).

## Criterios de aceptación
- [ ] Los eventos de la Fase 1 se registran con su origen y sin datos de más.
- [ ] El panel muestra las métricas del criterio de salida de la Fase 1 y la de V-6.
- [ ] La política de privacidad explica la medición y Yago la ha validado.
- [ ] Borrar la cuenta borra o anonimiza sus eventos.

## Tests requeridos
- Integración: cada evento se escribe con sus `props` permitidos; lista blanca; borrado con la cuenta; consultas del panel con datos de varias semanas.

## Notas y riesgos
- Datos personales: `security-reviewer` en T69a y T69c.
