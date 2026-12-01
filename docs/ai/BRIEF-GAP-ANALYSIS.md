# Análisis de diferencias: brief de quedadas frente a `main`

- **Fecha:** 2026-11-30, contra `main` 5c2c4dc5.
- **Brief:** [`BRIEF-2026-11-30-quedadas.md`](BRIEF-2026-11-30-quedadas.md). **Respuestas de Yago:** D-051 y D-052.
- **Leyenda:** ✅ existe y cumple · 🔧 existe, hay que cambiarla · 🆕 no existe · 🗑️ existe y se quita o se fusiona.
- Lo de la Fase 1 lleva su tarea; lo de fases posteriores solo se anota.

## 1. Entidades (brief §5)

| Entidad / campo | Hoy | Estado | Qué se hace |
|---|---|---|---|
| Quedada `titulo`, `descripcion`, `desnivel_m`, `plazas_max` | `events.title`, `description`, `elevation_gain_m`, `capacity` | ✅ | — |
| `tipo` | `MEETUP/TRAINING/RACE/TRIP` | 🔧 | Etiquetas y explicación de Q-7: `MEETUP` = Salida abierta, `TRAINING` = Entreno de comunidad, `RACE` = Carrera, `TRIP` → `EVENT` (Evento). «Privada» se modela como **visibilidad** (`PRIVATE`, solo por enlace), no como tipo, porque la visibilidad ya es un eje propio (`PUBLIC/COMMUNITY`). T57a |
| `organizadora` usuaria/comunidad | `organizer_id` + `community_id` opcional | 🔧 | Falta distinguir «en nombre de la comunidad» de «personal con contexto de comunidad». Campo `hosted_by_community boolean` (requiere ser miembro). T57a |
| `inicio` con zona | `starts_at` + `timezone` IANA (D-019) | ✅ | El año al mostrarla: BUG-149 / T58 |
| `duracion_estimada_min` | `ends_at` opcional | 🔧 | `duration_min` sustituye a «Termina»; `ends_at` se deriva. Las 12 h de D-038 siguen para visibilidad y chat; «celebrada» usa duración o 3 h (D-052.11). T57a |
| `recurrencia` | — | 🆕 | Fase 2 (Q-6) |
| `punto` obligatorio para publicar | `meeting_point_name`, `latitude`, `longitude`, `city`, opcionales | 🔧 | Obligatorio para publicar. T57b |
| `punto_visibilidad` | — | ❌ descartado (D-056) | T61 (reescrita) |
| `distancia_km` (lista en carrera) | `distance_km` único | 🔧 | Obligatoria para publicar (T57b). La lista de distancias, en Fase 3 (R-1) |
| `nivel` | `level` en la BD, sin usar desde D-045 | 🔧 | Vuelve con `ALL` y migración de valores (D-052.2). T57a |
| `ritmo_min_km`, `terreno`, `nadie_se_queda_atras`, `ruta`, `enlace_externo` | — | 🆕 | T57a |
| `estado` borrador/publicada/cancelada/celebrada | `SCHEDULED/CANCELLED` | 🔧 | `DRAFT` nuevo (T57b). «Celebrada» se calcula (inicio + duración o 3 h); se guarda cuando haga falta disparar «¿Fuiste?» (Fase 2, D-1) |
| Asistencia `voy/lista_espera/cancelada` | `GOING/WAITLIST/CANCELLED` + posición (D-038) | ✅ | — |
| Asistencia `puede_que_si` | — | 🆕 | `MAYBE`: no ocupa plaza ni entra en el chat. T62 |
| `distancia_elegida`, `fue` | — | 🆕 | Fase 3 (R-1) y Fase 2 (D-1) |
| Comunidad `nombre`, `foto`, `verificada` | sí (`verified_at`, V29) | ✅ | — |
| `zona` centro + radio | `city`, `province` en texto | 🆕 | Fase 2 (C-5, E-3) |
| `dias_habituales`, `niveles` | — | 🆕 | Fase 2 (C-5). La ficha de la Fase 1 (C-1) los muestra si existen y no deja hueco si no |
| roles capitana/miembro | `OWNER/MODERATOR/MEMBER` | ✅ | En la interfaz, OWNER y MODERATOR se llaman «capitanas». No se renombra en el código |
| `abierta` | `visibility PUBLIC/PRIVATE` + solicitudes de unión | ✅ | — |
| `quedadas_ultimos_30_dias` | `community_activity_stats.events_30d` (V28) | ✅ | Comprobar que cuenta solo publicadas (T65) |
| PeticionComunidad | — | 🆕 | Fase 2 (C-6) |
| Perfil `ciudad`, `privado` | `user_profiles.city`, `is_public_profile` | ✅ | — |
| Perfil zona (centro de la ciudad) | — | 🆕 | Coordenadas de la ciudad, nunca la posición real (D-052.12). T59a |
| Perfil `nivel` | `running_level` sin usar | 🔧 | Opcional, con la escala nueva y migración (D-052.2). En la interfaz, Fase 2 (P-1); la migración de valores va en T57a |
| Perfil ritmo, distancias, terreno, objetivo, comunidad principal | — | 🆕 | Fase 2 (P-1) |
| Publicacion `tipo`, `quedada_id` | `posts` sin tipo | 🆕 | Fase 2 (D-3, I-2) y 3 (logro). En la Fase 1, el Muro usa las publicaciones de comunidad que ya hay |
| Actividad, Logro, Reto | — | 🆕 | Fase 3 |
| Chat quedada/privado | `PRIVATE`, `GROUP` (usuarias), `COMMUNITY`, `EVENT` | 🔧 | Los grupos de usuarias se quedan dentro de «Privados» (D-052.5). El de comunidad se archiva en solo lectura (D-052.6). T65, T67 |
| Reporte | `reports` con `USER/MESSAGE/POST/COMMENT/EVENT/COMMUNITY` | ✅ | Revisar que el ⋯ esté en todas partes (T68) |
| Eventos de medición | — | 🆕 | Tabla propia (D-052.9). T69 |

## 2. Funcionalidades (brief §6)

### 6.1 Crear una quedada
| Código | Estado | Nota |
|---|---|---|
| Q-1 | 🆕 | Hoy hay un `+` en las cabeceras de Quedadas y Comunidades y otro `+` en Inicio para publicar. T63 |
| Q-2 | 🔧 | Faltan nivel, ritmo, terreno y «Nadie se queda atrás»; hay un «Más opciones» plegado. T57c (campos) y T64 (flujo) |
| Q-3 | 🔧 | `LocationPicker` se centra en la ciudad del perfil o en un centro por defecto. T64 |
| Q-4 | 🆕 | T57b + T57c |
| Q-5 | 🆕 | T64 |
| Q-6 | 🆕 | Fase 2 |
| Q-7 | 🔧 | Los tipos existen sin explicar. T57c |

### 6.2 Visibilidad
| Código | Estado | Nota |
|---|---|---|
| V-1 | 🆕 | Inicio es hoy un feed de publicaciones con sugerencias. T59 |
| V-2 | 🆕 | El feed solo tiene publicaciones. T59c |
| V-3 | 🆕 | Solo existen `EVENT_CANCELLED/JOINED/REMINDER/UPDATED`. Entra en la Fase 1 (D-052.14). T59d |
| V-4 | 🔧 | La ficha de comunidad tiene una pestaña de quedadas, pero no destaca la próxima. T65 |
| V-5 | 🆕 | `/events/:id` exige sesión; no hay Open Graph. T60 |
| V-6 | 🆕 | Marca manual en el panel (D-052.13). T69 |

### 6.3 Ficha y apuntarse
| Código | Estado | Nota |
|---|---|---|
| A-1 | 🔧 | Sin año (BUG-149), sin nivel, ritmo ni terreno. T58, T62 |
| A-2 | 🔧 | La organizadora sale, pero sin la fórmula «Quedada de…». T62 |
| A-3 | ❌ zona aproximada descartada (D-056): punto exacto para quien puede ver la quedada | T61 |
| A-4 | 🔧 | Apuntarme / Apuntada / lista de espera existen; falta «Puede que sí». T62 |
| A-5 | ✅ | V16: al apuntarse entra en el chat de la quedada |
| A-6 | ✅ | Recordatorios a 24 h y 2 h (V16). En la Fase 2, revisar que lleven el punto exacto y el enlace a mapas |
| A-7 | 🔧 | Lista de asistentes sin nivel ni «Primera quedada». Fase 2 |
| A-8 | 🔧 | Calendario `.ics` y compartir existen; «Denunciar» en el ⋯ de la quedada, comprobar. T62/T68 |

### 6.4 Después de la quedada — Fase 2
D-1 a D-3 🆕 · D-4 🔧 (el chat de quedada ya vive hasta fin + 7 días, V16; falta archivarlo fuera de la bandeja) · D-5 🆕.

### 6.5 Comunidades
| Código | Estado | Nota |
|---|---|---|
| C-1 | 🔧 | Cabecera estilo perfil de Instagram (miembros, quedadas). T65 |
| C-2 | 🔧 | Pestañas Publicaciones · Quedadas · Miembros + chat. T65 |
| C-3 | ✅ | Unirse y solicitud ya existen. Lo de «aparecen en Inicio» llega con T59 |
| C-4, C-5, C-6 | 🆕 | Fase 2 |
| C-7 | 🔧 | Verificar existe; fusionar no. T66 |

### 6.6 Inicio — Fase 2 (salvo V-1/V-2)
I-1 🔧 · I-2 🆕 · I-3 🔧 (hoy, vacío con sugerencias) · I-4 🔧 (`PushPermissionCard` sale en Inicio).

### 6.7 Explorar — Fase 2
E-1…E-10 🆕. Hoy: Buscar con mosaico (T53) y Quedadas con calendario + mapa (T56b). E-7: el contador del mapa ya cuadra con lo que devuelve el servidor; el «1 de 2» viene de quedadas sin coordenadas, que la búsqueda por rectángulo excluye (`EventSearchRepositoryImpl`, `between latitude`). Q-4 + la migración a borrador (T57b) lo resuelven.

### 6.8 Perfil — Fase 2
P-1 🆕 · P-2 🔧 · P-3 🔧 · P-4 🔧 (perfil privado y solicitudes en Notificaciones ya existen; quitar «Solicitado» de las listas, BUG-102) · P-5 Fase 4.

### 6.9 Mensajes
M-1 🔧 (T67) · M-2 🔧 (T67) · M-3 🆕 Fase 2 (hoy, `dm_policy`, D-018) · M-4 → archivar (D-052.6), en T65.

### 6.10–6.11 — Fase 3
R-1 🔧 (`RACE` existe) · R-2, R-3, L-1…L-6 🆕.

### 6.12 Seguridad
S-1 🔧 (T68) · S-2 🔧 sin sesión solo la ciudad (D-056.3, T60a) · S-3 🔧 Fase 2 (la suspensión existe, T23c2; falta cancelar sus quedadas futuras) · S-4 🆕 Fase 2.

### 6.13 Experiencia visual (Fase 1: UX-1…13, UX-18…20, UX-23)
| Código | Estado | Nota |
|---|---|---|
| UX-1…4 | 🔧 | `EventCard` existe (bloque naranja de fecha) pero se usa distinta en cada sitio y sin chips. T58 |
| UX-5 | ✅/🔧 | Ya es regla de `DESIGN.md` §1.4 |
| UX-6…9 | 🆕 | T63, T64 |
| UX-10, UX-11 | 🔧 | `EmptyState` y `Skeleton` existen; faltan ilustraciones (SVG propias, D-052.15). T70 |
| UX-12 | 🔧 | Choca con «Éxito: sin aviso» de `DESIGN.md`. Se resuelve en el propio botón (D-052.16). T62 |
| UX-13 | 🔧 | Tokens en `global.css`/`tokens.css` (T29). Se define en T58a y se aplica en T70 |
| UX-18, UX-20 | ✅/🔧 | Ya son reglas (`--touch-min`, AA); auditar en T70 |
| UX-19 | 🔧 | Barra solo con iconos por decisión anterior; cambia (D-052.10). T63 |
| UX-23 | 🆕 | T58a |

### P3 (vista de quedadas)
- **Año:** confirmado. `formatDateBadge` y `formatEventDateTime` (`features/events/utils/eventFormat.js`) nunca ponen el año. Afecta a la tarjeta (perfil, comunidad, búsqueda, día del calendario) y a la ficha. **BUG-149**.
- **Calendario que arranca lejos:** confirmado. `EventsCalendar` siempre abre en el mes actual (`currentMonth`); con quedadas en marzo de 2027, el mes visible está vacío. **BUG-150**, descartado por Yago (2026-12-01): abrir en el mes actual es lo esperable.
- **Días sin marcar:** en `main`, T51b/T56b ponen un punto por quedada. Si la grabación del 30-nov aún enseña la lista, el servidor no corre `main` (lo revisa Yago). La «lista» también puede ser la de las pestañas de perfil o comunidad, que siguen usando `EventCard`.
- **Mapa «1 quedada» con 2:** confirmado: las quedadas sin coordenadas no entran en la búsqueda por rectángulo. **BUG-151**, que resuelven T57b y su migración.

## 3. Reconciliación de tareas y bugs abiertos

| Tarea | Clasificación | Motivo |
|---|---|---|
| T43, T44 | **En pausa** | D-051: se decide al cerrar la Fase 1 |
| T52 | **Obsoleta** | El nivel vuelve (D-052.2). T52b (tabla de relleno) queda como referencia para P-1 |
| T53 | **Obsoleta en la Fase 2** | Explorar sustituye a Buscar (E-1). Lo hecho se queda hasta entonces |
| T56 | **Se reformula en la Fase 2** | El calendario pasa a ser un filtro de fecha de Explorar. En la Fase 1 nada (BUG-150 descartado) |
| T29 | **Se reformula** | Pasa a ser el sistema de diseño UX-13: T58a (definición) y T70 (aplicación) |
| T32 | **Se reformula** | Las recomendaciones sirven a V-1 (quedadas cerca) y a C-4. Se replantea al tocar Inicio en la Fase 2 |
| T37 | **Se reformula** | Desaparece el modo de escritura del chat de comunidad, que se archiva. Se queda para grupo y quedada |
| T38 | **Se reformula** | Muro: avisos solo de capitanas, firmados por la comunidad (D-052.7). T65 |
| T07c, T23, T24, T26, T27, T28, T45c, T48, T49, T55b, T55e, T41 | **Se mantienen** | No chocan con el brief. T41 sigue sin fecha |
| T34 (monetización) | **Se mantiene, sin fecha** | El brief no la toca; con 20–30 usuarias no empuja el ciclo |
| Bugs abiertos (BUG-118, BUG-86, BUG-135–140, BUG-148…) | **Se mantienen** | Ninguno queda obsoleto por el brief. BUG-102 («Solicitado» en listas) se revisa con P-4 en la Fase 2 |
| **Nuevas** | T57–T70, BUG-149–151 | Ver `ROADMAP.md`, «Fase Q1» |
