# Guía de producto — Asaltamontes Female (2026-12-02)

> **Nota (2026-12-02):** guía que Yago entregó el 2026-12-02 para reorientar la hoja de ruta. Se guarda aquí **corregida con sus respuestas** (D-058 a D-071): donde el texto original chocaba con decisiones vigentes, se indica con «**Corregido:**». No sustituye al [brief del 30-11](BRIEF-2026-11-30-quedadas.md), lo completa: el brief sigue siendo la especificación de pantallas y modelo; esta guía añade posicionamiento, principios de publicidad, métricas, las propuestas P1–P14 / M1–M7 y el plan por fases A–C.
> Auditoría frente al código: [`AUDITORIA.md`](AUDITORIA.md). Métricas: [`METRICAS.md`](METRICAS.md). Plan: [`ROADMAP.md`](ROADMAP.md), «Fases A–C».

## 1. Contexto y tesis

Red social para mujeres que corren (trail y running), impulsada por el club Asaltamontes Female, asociación sin ánimo de lucro de Vigo. Comunidades en Vigo y Madeira; previsión de unas 2.000 usuarias. Una sola persona la desarrolla en su tiempo libre. PWA en beta privada con 20–30 usuarias.

- **Tesis:** compite con el grupo de WhatsApp del club al organizar salidas, y gana en **descubrimiento**: una mujer nueva no encuentra un grupo de WhatsApp, pero sí una quedada en la app.
- **Promesa:** «Encuentra con quién salir a correr esta semana. Mujeres de tu zona, a tu ritmo.»
- **Retención:** las usuarias vuelven porque correr con otras se vuelve costumbre. Ciclo: descubrir → apuntarse → ir → guardar el recuerdo → repetir la semana siguiente. Lo que no empuja el ciclo es secundario.

## 2. Principios no negociables

**Producto**
- Se premian constancia y participación, nunca rendimiento. Sin rankings de ritmo, km ni velocidad.
- «Nadie se queda atrás»: el ritmo se adapta a la más lenta.
- Seguridad por diseño: reportes, bandeja de solicitudes para mensajes de desconocidas, edad mínima 16 años. **Corregido:** no hay ubicación aproximada; la protección es **quién puede ver** la quedada (D-056). Sin sesión, solo la ciudad.
- Métricas de asistencia real, no de tiempo en la app. Nada de patrones adictivos (scroll infinito como centro, exceso de notificaciones, rachas que castigan).

**Publicidad y marcas**
- Sin segmentación con datos personales: igual para todas o contextual (comunidad, quedada), nunca por perfil, ubicación o actividad.
- Lo patrocinado **no usa la recomendación personalizada**: solo contexto (comunidad, zona de la quedada, fecha), con etiqueta y tope (M5).
- A las marcas, solo cifras agregadas (impresiones, clics, asistentes confirmadas, canjes), nunca datos individuales. **Solo cuentan asistencias confirmadas** (D-063).
- Todo contenido pagado lleva «Publicidad».
- Excluidas: alcohol, apuestas, tabaco/vapeo, productos adelgazantes, cirugía estética.
- Sin colaboraciones pagadas de usuarias (influencers). No se paga a organizadoras ni coordinadoras por métricas de asistencia.

**Alcance**
- La app no gestiona la membresía del club (sin cuotas ni distintivos de socia).
- Densidad en Vigo antes que expansión.
- Responsable del tratamiento: la asociación; encargado: el desarrollador (D-028).

## 3. Posicionamiento

«La forma más fácil y segura de empezar, y de no dejar, a correr acompañada.» Público de más valor: principiantes y recién llegadas a una ciudad.

| Competidor | Qué hace bien | Dónde ganamos | Qué NO debemos hacer |
| --- | --- | --- | --- |
| Grupo de WhatsApp | Organizar a quien ya está dentro | Descubrimiento, estructura (plazas, nivel, ritmo), recordatorios | Un chat genérico como centro de la app |
| Strava Clubs | Registro y rendimiento | El antes: con quién, cuándo, a qué ritmo; sin comparaciones | Tracking GPS propio, rankings, segmentos |
| Meetup | Eventos genéricos | Nicho, confianza, seguridad, gratis para organizadoras | Plataforma de eventos de pago genérica |
| Instagram | Compartir fotos | Lo usamos como escaparate de los recuerdos | Feed algorítmico, seguidoras como centro |

Cualquier tarea que acerque la app a la columna «Qué NO debemos hacer» se marca para revisión.

## 4. Propuestas de producto

Prioridad: Alta = próximos 1–3 meses; Media = tras el despliegue completo; Baja = más adelante. Cada una enlaza su decisión y su tarea en [`AUDITORIA.md`](AUDITORIA.md).

- **P1 Quedadas recurrentes (Alta).** Series semanales o quincenales que generan ocurrencias; apuntarse a la serie o a sueltas; recordatorio antes de cada una; cancelar o modificar una ocurrencia sin romper la serie. Criterio: «Martes 19:00, Samil, 6:30 min/km» avisa cada semana sin acción adicional. Añadidos de Yago contra apuntadas fantasma (D-065).
- **P2 Confirmación de asistencia (Alta, requisito de métricas).** «¿Fuiste?» a la usuaria y marca de la organizadora; estados apuntada / asistió / no asistió / canceló / sin confirmar (D-063).
- **P3 Primera quedada sin miedo (Alta).** «Bienvenidas principiantes» y «ritmo de la más lenta»; anfitriona por quedada; ficha con foto del punto, qué llevar, duración real, parada, reagrupamiento; aviso «X viene por primera vez»; onboarding que acaba en «apúntate a tu primera quedada».
- **P4 Herramientas para organizadoras (Alta).** Crear o duplicar en menos de 30 s; mensaje rápido a las apuntadas; quién repite y quién lleva semanas sin venir (solo la organizadora); reconocimiento «Ha organizado 20 quedadas».
- **P5 Recuerdo compartible y enlaces públicos (Alta).** Tarjeta tras la quedada exportable para historias; Open Graph; ficha visible sin registro, apuntarse con cuenta. **Corregido:** sin sesión, solo la ciudad, nunca el punto ni nombres (D-052.4, D-056.3, D-067).
- **P6 «Repetir con ellas» (Media).** Sugerir la siguiente de la misma organizadora, serie o comunidad.
- **P7 Constancia sin castigo y retos de comunidad (Media).** «4 de las últimas 6 semanas»; logros por asistir y organizar; retos colectivos; sin rankings.
- **P8 Resumen semanal (Media).** «Esta semana cerca de ti: N quedadas a tu ritmo», configurable, con tope global de notificaciones.
- **P9 Recuperación humana (Media).** Aviso a la organizadora (no a la usuaria) si una habitual lleva semanas sin venir; la organizadora decide.
- **P10 Navegación (Alta).** Inicio empieza por «Quedadas esta semana»; feed, seguidoras y mensajes con menos protagonismo; **Decidido:** seguidoras privadas; en público, nº de asistidas, logros y comunidades; lista de asistidas solo para amigas (D-072).
- **P11 Coordinadora de comunidad (Alta).** Persona de referencia designada por la dirección. **Corregido:** no es un rol nuevo; son la propietaria y las moderadoras de una comunidad oficial, con gestión desde el panel (D-061).
- **P12 Gobernanza de comunidades (Alta).** Zona obligatoria (lista de zonas, D-064), requisito mínimo para crear, aviso de duplicado, ocultar inactivas, archivado con aviso.
- **P13 «Oficial Asaltamontes» y tipos de quedada (Alta).** Un único distintivo = la verificación actual (D-060). Tipos: **Oficial** (firmada por una comunidad oficial), **De miembro** («Quedada de [nombre]» en una comunidad), **Personal** — **Corregido:** «Solo amigas» (seguimiento mutuo), **sin enlace público** y con punto exacto para quien la ve (D-056, D-059). Límite de 3 abiertas (D-062). **Corregido:** obligatorios para publicar: punto, distancia, nivel y terreno (T57b); ritmo opcional y plazas vacías = sin límite (D-068). Aviso de duplicado; pasadas fuera de las listas (ya existe, T56).
- **P14 Recomendación puntuada, etiquetas y búsqueda (Alta).** Relevancia y después confianza, huecos para organizadoras con trayectoria, etiquetas cerradas, filtros por zona, fecha, ritmo, nivel, terreno y horario. Lo patrocinado fuera (D-066).

## 5. Propuestas para marcas

Se vende **presencia en quedadas reales**, no impresiones. Todas cumplen §2.

- **M1 Quedada patrocinada (Alta).** «Quedada con [marca]», aporte tangible, etiqueta «Publicidad», asistentes confirmadas.
- **M2 Reto de comunidad patrocinado (Media).** Basado en asistencia; bases legales publicadas.
- **M3 Ventajas y códigos (Media).** Igual para todas o por comunidad. **Corregido:** código genérico por campaña; se mide «Veces que se vio el código», no canjes (D-073.2).
- **M4 Informe agregado (Alta).** Desde el panel; umbral 5 («< 5»), agregado por campaña o por mes (D-073.3); PDF o CSV.
- **M5 Límite de contenido pagado (Alta).** Tope configurable (propuesta 1 de cada 10); nunca primera posición salvo relevancia por zona y fecha.
- **M6 Perfil de marca (Media).** No existe hoy.
- **M7 Origen del patrocinio (Baja).** Dato interno y agregado; sin pagos automáticos.

Marcas objetivo (contexto, no tareas): tiendas de running locales, fisio y podología, nutrición deportiva, producto deportivo femenino. Primer candidato: los patrocinadores de la carrera de relevos.

## 6. Plan por fases

El despliegue completo se decide por métricas: al cumplir la puerta de la Fase B, con **revisión obligatoria el 2027-03-31** si no se ha alcanzado (D-058). Detalle y tareas en [`ROADMAP.md`](ROADMAP.md).

1. **Fase 0** — auditoría, decisiones y reajuste de lo existente (T1–T9).
2. **Fase A** — P2, P13, P11, P1, P10 y métricas. Puerta: una quedada semanal fija en Vigo, 4 semanas seguidas, ≥ 3 asistentes confirmadas.
3. **Fase B** — P14, P12, P3, P5, P4. Puerta: ≥ 50 % de las nuevas se apunta en sus primeros 7 días.
4. **Fase C** — M5, M1, M4. Puerta: un patrocinador local cerrado y un informe enviado.
5. **Después** — P6–P9, M2, M3, M6, M7, logros, carreras, Strava, app nativa. Revisión de las reglas (T9) a los 3 meses con datos.

## 7. Decisiones ya tomadas al entregar la guía (T1–T9)

Registradas en `DECISIONS.md` D-058: coordinadoras designadas por la dirección (T1); sin pagos por métricas (T2); comunidades abiertas con barrera suave (T3); zona obligatoria, tema opcional, temas como etiquetas (T4); un único distintivo oficial (T5); tres tipos de quedada (T6); relevancia y luego confianza (T7); lo patrocinado sin personalización (T8); empezar restrictivas y abrir con datos (T9).
