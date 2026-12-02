# Métricas de Asaltamontes Female

- **Fecha:** 2026-12-02. **Origen:** guía de producto §5 y brief §9. **Decisiones:** D-052.9 (medición en tabla propia, sin terceros), D-063 (solo cuentan asistencias confirmadas).
- **Principio:** se mide asistencia real, no tiempo en la app. **No son métricas de éxito:** tiempo en la app, número de publicaciones, seguidoras ni usuarias registradas sin actividad.
- **Escala:** con 20–30 usuarias, números absolutos (no porcentajes sueltos). Todo agregado; ninguna cifra identifica a una persona.

## Definiciones

«Asistencia confirmada» = `fue = sí` en una quedada celebrada, por respuesta de la usuaria o marca de la organizadora; si se contradicen, manda la organizadora (D-063). «Sin confirmar» no cuenta ni como asistencia ni como falta. Semana = semana ISO (lunes a domingo) en `Europe/Madrid`. Ciudad = zona de la comunidad (D-064) o, sin comunidad, la ciudad de la quedada.

| Métrica | Definición | Para qué | Cómo se calcula | Estado |
|---|---|---|---|---|
| **Asistentes únicas / semana** (principal) | Usuarias distintas con ≥ 1 asistencia confirmada en la semana, por ciudad | Salud del producto | `COUNT(DISTINCT user)` sobre asistencias confirmadas cuya quedada empieza en la semana | Necesita T79; panel T69c |
| Asistentes únicas / mes | Igual, por mes natural | Cifra estrella para marcas | Igual, por mes | T79, T69c |
| Repetición a 30 días | % de asistentes de un periodo que vuelven a asistir en los 30 días siguientes a su asistencia | Retención real | Cohorte por semana de primera asistencia del periodo | T79, T69c |
| Activación a 7 días | % de usuarias nuevas que se apuntan (`GOING`, no `MAYBE`) en sus primeros 7 días. Objetivo ≥ 50 % (puerta de la Fase B) | Onboarding | Altas de la semana frente a apuntadas con `joined_at ≤ alta + 7 d` | Calculable ya con `event_attendees`; panel T69c |
| Primera asistencia | % de usuarias nuevas con asistencia confirmada en sus primeros 14 días | Abandono antes de la primera salida | Altas frente a asistencias confirmadas en 14 días | T79, T69c |
| Quedadas activas / semana | Quedadas con ≥ 3 asistentes confirmadas, por ciudad | Oferta y densidad | Por quedada celebrada en la semana | T79, T69c |
| Organizadoras activas | Usuarias que han organizado ≥ 1 quedada publicada y celebrada en los últimos 30 días | Riesgo de oferta | Sobre `events` (organizadora, estado, inicio) | Calculable ya; panel T69c |
| Quedadas duplicadas como post (V-6) | Quedadas marcadas a mano «Duplica una quedada» por semana. Objetivo: 0 | Control de que las quedadas se ven | Marca de la administración (D-052.13) | T69c |
| Métricas de marca | Impresiones, clics, asistentes confirmadas y «Veces que se vio el código» (no «canjes», D-073.2) por contenido patrocinado, agregados **por campaña o por mes** (nunca por quedada suelta) y con umbral 5: por debajo, «< 5» (D-073.3) | Informe a marcas | Eventos de producto (T69a) + asistencias confirmadas | T91–T93 |

## Puertas de fase

- **Fase A:** una quedada semanal fija en Vigo, 4 semanas seguidas, con ≥ 3 asistentes confirmadas cada vez.
- **Fase B:** activación a 7 días ≥ 50 %. Despliegue completo al cumplirla; **revisión obligatoria el 2027-03-31** si no se ha alcanzado (D-058.4).
- **Fase C:** un patrocinador local cerrado y un informe enviado.

## Dónde se ven

- Panel de administración (T69c): todas, por ciudad y semana.
- Coordinadoras (T69c): las de su comunidad, agregadas, sin nombres.
- Marcas: solo el informe de su campaña (T93).
