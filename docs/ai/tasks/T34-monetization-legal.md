# T34 — Marco legal para la monetización y la apertura al público

- **Estado:** pendiente
- **Fase:** C (requisito de T91; D-074.4) · **Área:** marcas · **Prioridad:** alta
- **Depende de:** — (el hosting público ya está resuelto, D-029)
- **Ajuste (D-074.4):** el alcance se actualiza con la guía (§2, publicidad) y D-073: «Publicidad» y nombre de quien paga, categorías excluidas, cifras agregadas por campaña o mes con umbral 5, «Veces que se vio el código», sin influencers ni pagos por métricas. Revisión jurídica antes de la primera campaña.
- **Rama sugerida:** `docs/T34-monetization-legal` (textos) + `feat/T34x-*` para lo que toque código
- **Cierra bugs:** —
- **Tamaño:** L (dividir cuando se especifique)

## Objetivo
Dejar los textos legales y la app listos para abrir Asaltamontes al público y meter marcas, según D-028, y quitar la marca de «BORRADOR».

## Contexto
- Textos en `frontend/src/features/legal/legalDocuments.js` (versionados con `TERMS_VERSION`, que hay que subir junto con `asaltamontes.legal.terms-version`).
- Responsable: la asociación (D-028). Durante la demo los textos siguen siendo borrador (Q7 de T25).
- Yago prevé contratar un servidor (VPS) para la beta pública, servido en un subdominio del dominio ya comprado (p. ej. `app.<dominio>`).

## Alcance
### Textos (se especifican con las respuestas pendientes)
- **Política de publicidad y patrocinios:** formatos, etiqueta «Publicidad», sectores no admitidos, que no se segmenta con datos personales y qué reciben las marcas.
- **Aviso legal (LSSI art. 10):** datos de la asociación, registro de asociaciones y número de inscripción.
- **Privacidad:** proveedor del VPS como subencargado (país del centro de datos, preferiblemente en la UE), quitar Tailscale si deja de usarse, y añadir Sentry y el servicio de disponibilidad si se activan (T27).
- **Términos:** relación con las marcas y responsabilidad en quedadas o retos patrocinados.
- Política de re-aceptación al cambiar los términos (hoy fuera de alcance, Q5 de T25).
### Fuera de la app (Yago y la asociación)
- Acuerdo de encargo del tratamiento entre la asociación y Yago (RGPD art. 28).
- Registro de actividades de tratamiento de la asociación y revisión de la necesidad de una evaluación de impacto (ubicaciones de quedadas, menores de 16 y 17 años).
- Que los estatutos cubran la actividad, y la tributación de los patrocinios (gestoría).
- Revisión jurídica de todos los textos antes de quitar «BORRADOR».
### Producto (tareas futuras, sin especificar)
- Perfiles de marca, anuncios en el feed, quedadas o retos patrocinados y ventajas para usuarias, siempre con la etiqueta «Publicidad · <marca>».
- Panel de cifras agregadas para marcas.

## Fuera de alcance
Banner de consentimiento de cookies: no hace falta mientras se cumpla D-028 (sin segmentación, analítica con cookies ni píxeles).

## Criterios de aceptación
- [ ] Textos revisados por un profesional y marca de borrador retirada con el OK de Yago.
- [ ] Cada servicio externo en uso aparece en la política de privacidad.
- [ ] Todo contenido pagado se ve como «Publicidad» con el nombre de la marca.

## Tests requeridos
- Vitest de las páginas legales nuevas y de la etiqueta de publicidad.

## Notas y riesgos
- Preguntas abiertas: qué datos reciben las marcas (D-028), el dominio definitivo y el proveedor del VPS.
- Los textos los valida la asociación o un profesional, no Claude.
