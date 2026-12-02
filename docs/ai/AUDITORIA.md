# Auditoría de la guía de producto frente al código

- **Fecha:** 2026-12-02, contra `main` 6ea50ccf (migraciones hasta V49).
- **Guía:** [`GUIA-2026-12-02-producto.md`](GUIA-2026-12-02-producto.md). **Decisiones:** D-058 a D-071.
- **Antecedente:** [`BRIEF-GAP-ANALYSIS.md`](BRIEF-GAP-ANALYSIS.md) (brief del 30-11). Esta auditoría solo detalla lo que la guía añade o cambia.
- **Estados:** *Hecho* · *Parcial* (qué falta) · *No existe*.

## 1. Propuestas de producto y de marcas

| Propuesta | Estado | Qué hay hoy | Qué falta → tarea |
|---|---|---|---|
| **P1** Recurrentes | No existe | Recordatorios 24 h / 2 h por quedada (`EventReminder`, `reminder_24h_sent_at`) | Series, ocurrencias, apuntarse a la serie, interruptor de recordatorios, anti-fantasma → **T80** |
| **P2** Asistencia | No existe | `AttendeeStatus` GOING/WAITLIST/MAYBE/CANCELLED; «celebrada» acordada (D-052.11) sin nada que la dispare | «¿Fuiste?», marca de la organizadora, «sin confirmar» → **T79** |
| **P3** Primera quedada sin miedo | Parcial | Nivel con `ALL`, `no_one_left_behind`, `duration_min`, descripción (V46) | Anfitriona, «viene por primera vez», foto del punto, qué llevar, parada, reagrupamiento → **T87**; onboarding mínimo → **T86** |
| **P4** Organizadoras | Parcial | Chat de la quedada (escribe a todas, con push); avisos de cambio y cancelación | Duplicar → T64b (ya en Q1); quién repite / quién falta, contador «Ha organizado N» → **T88** |
| **P5** Recuerdo y enlaces | Parcial | Compartir enlace y `.ics`; ficha pública y Open Graph especificadas en T60 (pendiente) | Tarjeta de recuerdo exportable → **T89**; ficha pública → T60 (con D-067) |
| **P6** Repetir con ellas | No existe | — | Después del despliegue |
| **P7** Constancia y retos | No existe | — | Después del despliegue (D-071.1) |
| **P8** Resumen semanal | No existe | `push_preferences` (solo chat y vista previa) | Después del despliegue (D-071.2) |
| **P9** Recuperación humana | No existe | — | Después del despliegue (D-071.3) |
| **P10** Navegación | Parcial | Franja «Próximas cerca de ti» encima del feed (T59a/b); barra Inicio·Quedadas·+·Comunidades·Perfil (T63) | Feed en segundo plano, contadores de seguidoras (D10 pendiente) → **T90** |
| **P11** Coordinadora | Parcial | OWNER/MODERATOR con moderación de quedadas (D-026, `isCommunityStaff`); verificación por la administración (T33) | Roles desde el panel, regla de propietaria, criterios visibles → **T76**; métricas por comunidad → **T81** |
| **P12** Gobernanza de comunidades | Parcial | `city`/`province` libres; nombre único; `VerifiedGuard` (desactivable); `community_activity_stats.events_30d` (V28) | Zonas y aviso de duplicado → **T82**; requisito, ocultar y archivar → **T83**; fusión → T66 (ya en Q1) |
| **P13** Oficial y tipos | Parcial | Sello de verificada; «Quedada de X ✓» en cualquier comunidad; quedada de miembro; obligatorios para publicar (T57b); pasadas fuera de las listas (T56) | Fusión del sello y firma solo en oficiales → **T75**; «Solo amigas» → **T72** (reajuste); límite y aviso de duplicado → **T78**; distintivo de cuenta → **T77** |
| **P14** Recomendación, etiquetas, búsqueda | Parcial | «Próximas cerca» ordena por fecha en un radio (T59a); recomendación puntuada de comunidades con peso de verificada (T32a); filtros: tipo, ciudad, distancia, mapa, fecha, organizadora | Etiquetas y filtros de nivel, ritmo, terreno y horario → **T84**; puntuación de quedadas → **T85** |
| **§5** Métricas | Parcial | Panel con cifras agregadas (`AdminStatsDto`); eventos de producto especificados en T69 (pendiente) | Métricas de asistencia → **T81** (necesita T79 y T69a) |
| **M1** Quedada patrocinada | No existe | Solo principios (D-028) y T34 (texto legal, pendiente) | → **T91** (D11 pendiente) |
| **M2** Reto patrocinado | No existe | — | Después del despliegue |
| **M3** Ventajas y códigos | No existe | — | Después del despliegue (D12 pendiente) |
| **M4** Informe agregado | No existe | — | → **T93** (D13 pendiente) |
| **M5** Límite de pagado | No existe | — | → **T92** |
| **M6** Perfil de marca | No existe | — | Lo mínimo, en **T91**; el perfil completo, después |
| **M7** Origen del patrocinio | No existe | — | Después del despliegue |
| Puesta en marcha (D-069.3) | — | — | → **T74** |
| Primeros pasos y estados vacíos (D-069) | Parcial | Estados vacíos de texto corto (D-053.2); ninguno en Inicio | → **T86** |

## 2. Choques detectados y cómo se resolvieron

| Choque | Resolución |
|---|---|
| Ubicación aproximada en quedadas personales (guía §3, P13) frente a D-056 | Se mantiene D-056; guía corregida |
| Personal «solo seguidoras **o enlace**» frente a D-057 | Sin enlace; y «seguidoras» pasa a «amigas» (mutuo) porque seguir a un perfil público no requiere aprobación (D-059) |
| Ritmo y plazas obligatorios (P13) frente al brief | Se mantiene el brief, con empujón para el ritmo (D-068) |
| Orden de la Fase A frente a la Fase Q1 en curso | Cerrar lo que está en vuelo y luego P2 + P13 (D-058.5) |
| «Quedada de X ✓» en cualquier comunidad frente a T5 | Solo comunidades oficiales (D-060) |
| Coordinadora designada por la dirección frente a OWNER = creadora | Gestión desde el panel y regla de propietaria (D-061) |
| «Ningún estado vacío en Inicio» (D-053.2) frente a enseñar a usar la app | Tarjeta «Primeros pasos» que se puede cerrar (D-069) |
| Renombrar la comunidad quita el sello frente a la fusión de Vigo | Renombrar desde la administración no lo quita (D-060.6) |

## 3. Decisiones pendientes

| ID | Pregunta | Recomendación de Claude | Afecta a |
|---|---|---|---|
| **D10** | ¿Contadores de seguidoras visibles? | Solo para la propia usuaria (contadores y listas); en público, quedadas asistidas y comunidades | T90 |
| **D11** | ¿Quién gestiona el contenido de marca? | Solo administración al principio | T91 |
| **D12** | ¿Códigos genéricos o únicos? | Genérico por campaña; el canje se mide por «Ver código» (agregado) más lo que informe la marca | M3 |
| **D13** | ¿Umbral mínimo de agregación? | 5; por debajo se muestra «< 5» | T93 |
| — | Propietarias actuales de las comunidades y lista para la migración a zonas | Yago ejecuta las consultas cuando tenga acceso | T76, T82 |
