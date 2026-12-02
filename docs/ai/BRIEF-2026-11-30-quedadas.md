# Asaltamontes Female — Brief de producto para el traspaso

Nov 30, 2026 · @Yago

> **Nota de traspaso (2026-11-30):** este es el texto del brief tal como lo entregó Yago. Es la **especificación de referencia** del producto (D-052). Sus respuestas a las dudas del análisis de diferencias están en `DECISIONS.md` D-051 y D-052, y **prevalecen sobre este texto donde lo matizan** (p. ej. qué ve alguien sin sesión, D-052.4). El plan de la Fase 1 está en `ROADMAP.md` («Fase Q1») y en las fichas T57–T70.

> **Actualización (2026-12-02):** la [guía de producto del 2026-12-02](GUIA-2026-12-02-producto.md) completa este brief con el **posicionamiento** frente a WhatsApp, Strava, Meetup e Instagram, los **principios de publicidad y marcas** (sin segmentación, «Publicidad» siempre, categorías excluidas, sin influencers ni pagos por métricas), la edad mínima de 16 años, las **métricas** ([`METRICAS.md`](METRICAS.md)) y el plan por fases A–C. Además corrige: la quedada personal es «Solo amigas» (D-059), solo las comunidades oficiales firman quedadas (D-060) y la zona de comunidad es una lista de zonas de la administración (D-064, sustituye a C-5 en ese punto). No hay `VISION.md` ni `PRINCIPIOS.md`: su contenido es el §3 de este brief más esa guía (D-058.3).

Este documento redefine el enfoque de la app alrededor de las quedadas y debe usarse como especificación de referencia para adaptar el producto existente.

## 1. Cómo usar este documento

Este brief se ha escrito fuera del proyecto, a partir de un recorrido grabado de la app y de las respuestas del equipo, para no arrastrar las decisiones previas. **Donde contradiga el enfoque, las issues o el contexto que ya tienes, manda este documento**, salvo que el código o los datos muestren que algo de aquí es técnicamente inviable o se basa en un dato erróneo. En ese caso, señálalo antes de cambiar nada.

Cómo proceder, en este orden:

1. **Lee el documento entero antes de tocar código.** Las secciones 3 y 4 (tesis y decisiones) gobiernan todas las demás.
2. **Haz un análisis de diferencias.** Compara cada funcionalidad de la sección 6 y cada entidad de la sección 5 con lo que existe hoy en el código y en el modelo de datos. Para cada una indica: ya existe y cumple, existe pero hay que cambiarla, no existe, o existe y hay que quitarla o fusionarla.
3. **Reconcilia las issues pendientes.** Clasifica cada issue abierta como: se mantiene, se reformula según este brief, queda obsoleta, o es nueva. No borres issues sin confirmación de la persona; márcalas.
4. **Propone el plan de la Fase 1** (sección 9) en tareas pequeñas y verificables, con los criterios de aceptación de este documento. Espera confirmación antes de empezar.
5. **Antes de eliminar cualquier funcionalidad o dato existente** (sección 7), confirma con la persona y prevé migración de datos si los hay.

**La forma importa tanto como la función.** El objetivo no es solo añadir campos y pantallas, sino cambiar cómo se percibe el contenido: que se entienda de un vistazo, que crear sea fácil e intuitivo y que la app resulte agradable de ver. La sección 6.13 recoge esos criterios y es obligatoria en todas las fases. Para cambios visuales, presenta primero una propuesta antes de implementarla.

Convenciones del documento:

- Los nombres de entidades y campos son conceptuales. Adáptalos a la nomenclatura del código existente; no renombres por renombrar.
- "Debe" es obligatorio para dar la fase por terminada. "Puede" o "opcional" queda a criterio de implementación.
- Los textos de interfaz entre comillas son propuestas de redacción en español, no literales cerrados.
- No añadas funcionalidades que no estén aquí sin pasarlas por el principio de la sección 3: ¿empuja algún paso del ciclo central?

## 2. Contexto y estado actual

**Qué es:** red social para mujeres corredoras, impulsada por el club Asaltamontes Female (Galicia), que además organiza una carrera femenina por relevos en equipos de 4. Hay comunidades en Vigo y Madeira y la ambición es una red de grupos locales en varias ciudades y países.

**Estado:** PWA en beta con 20–30 usuarias y poca concurrencia. Login con Google o email, verificación solo por email, moderación con baneo. Panel de administración con métricas básicas.

**Lo que ya existe (visto en la app):** feed con posts de usuarias y de comunidades; mensajes (privados, de comunidad y de quedada en una sola lista); perfil con seguidoras, siguiendo y pestañas Publicaciones / Quedadas / Comunidades; quedadas como objeto propio con título, tipo, inicio, fin opcional, lugar con mapa (Leaflet + OpenStreetMap), descripción, distancia, chat, añadir a calendario, compartir y asistentes; pestaña Quedadas con Todas / Mías y vistas lista, calendario y mapa; comunidades con miembros, chat, publicaciones, quedadas y verificación a petición; búsqueda con Personas / Comunidades / Quedadas. No hay integración con Strava ni con relojes.

**Problemas observados que este brief resuelve:**

| # | Problema | Evidencia |
| --- | --- | --- |
| P1 | Las quedadas no se ven: el equipo las duplica como post de texto en el feed para que alguien las encuentre | Post "viernes 27 a las 19:15… se ruega confirmación de asistencia" con 0 respuestas |
| P2 | Una quedada no da información para decidir si ir | Sin nivel, ritmo, terreno ni plazas; punto de encuentro "Por definir" en una quedada publicada |
| P3 | Errores en la vista de quedadas | La lista no muestra el año (quedadas de marzo de 2027); el mapa dice "1 quedada" con 2 creadas; el calendario no marca días con quedadas y arranca lejos de ellas |
| P4 | Comunidades duplicadas en la misma ciudad | "Vigo y alrededores ESP" y "Asaltamontes Vigo", creadas sin querer |
| P5 | Comunidad, quedada y chat desconectados | Cada uno en su pestaña; la lista de mensajes mezcla todo y tiene conversaciones vacías |
| P6 | El perfil no dice nada de la corredora | Solo seguidoras, siguiendo y fotos |
| P7 | Descubrir está vacío para una usuaria nueva | "Aún no hay nada que descubrir" |
| P8 | Demasiadas opciones para el uso real | Tres vistas para dos quedadas, tres tipos de chat, pestañas de comunidad vacías, campos que no ayudan |
| P9 | Nada identifica la app como de running fuera de los textos | Sin datos de carrera, sin actividad vinculada |

## 3. Tesis de producto y principios

**Tesis:** la app no compite con Instagram en compartir fotos; compite con el grupo de WhatsApp del club en organizar salidas. Su promesa: *"Encuentra con quién salir a correr esta semana. Mujeres de tu zona, a tu ritmo."* **La quedada es el objeto central**; feed, perfil, mensajes, mapa, logros y Strava existen para empujar algún paso del ciclo.

**Ciclo central (toda funcionalidad debe servir a uno de estos pasos):**

1. **Descubre:** encuentra quedadas y comunidades cerca y a su nivel (Explorar, mapa, Inicio, enlace compartido).
2. **Se apunta:** un toque en "Voy"; entra en el chat de la quedada.
3. **Corre en grupo:** recordatorio y punto exacto; compromiso de que nadie se queda atrás. *Es el paso que mide el éxito.*
4. **Guarda el recuerdo:** confirma que fue, sube la foto de grupo, registra su marca si quiere.
5. **Vuelve:** su comunidad y su entreno fijo la devuelven a la siguiente quedada. Bucle de captación: los álbumes y los enlaces compartidos atraen a usuarias nuevas al paso 1.

**Principios de decisión:**

- **Del móvil a la calle.** Una funcionalidad entra si acerca a una usuaria a presentarse en una quedada o a volver a la siguiente. Si no, no entra o se elimina.
- **Nadie se queda atrás.** Nivel y ritmo siempre visibles antes de apuntarse. Se premia constancia y participación, nunca rendimiento: sin rankings de ritmo ni de km entre usuarias.
- **El recuerdo pertenece a la salida.** Fotos, logros y marcas se vinculan a la quedada donde ocurrieron.
- **Un concepto, una forma.** Todo lo que tiene fecha y lugar es una Quedada (los eventos y carreras son tipos de quedada). Un solo sitio para encontrar cosas (Explorar).
- **Menos es más en beta.** Con 20–30 usuarias, cada opción de más reparte una atención escasa. Ante la duda, quitar o fusionar.
- **Seguridad por diseño.** Sin verificación de identidad fuerte, la protección viene de cómo se muestran ubicaciones, mensajes y organizadoras.
- **Nunca vacío.** Ninguna pantalla de entrada (Inicio, Explorar, comunidad) puede mostrar un estado vacío sin una acción alternativa.

## 4. Decisiones ya tomadas y restricciones

| Tema | Decisión | Consecuencia obligatoria |
| --- | --- | --- |
| Plataforma | PWA ahora, con proyección a nativa | Todo lo de Fases 1–3 debe funcionar en web móvil. Integraciones de salud nativas (Apple Salud, Health Connect) quedan fuera hasta que haya app nativa. No introducir dependencias que impidan migrar a nativo |
| Quién crea quedadas | Cualquier usuaria, en su nombre o en el de una comunidad | Crear en nombre de una comunidad requiere ser miembro de ella. La UI distingue siempre "Quedada de \[Comunidad\] ✓" de "Quedada de \[Usuaria\]" |
| Punto exacto | Depende de quién organiza (recomendación aceptada salvo que la persona diga lo contrario) | Quedada de comunidad verificada: punto exacto visible para todas. Quedada personal: zona aproximada hasta apuntarse; la organizadora puede hacerla pública |
| Membresía del club | No se tiene en cuenta por ahora | Sin distintivos de socia, cuotas ni descuentos en la app |
| Verificación de usuarias | Solo email, con moderación y baneo | Botón de reportar en quedadas, perfiles, posts y mensajes. Mensajes de desconocidas en una bandeja de solicitudes |
| Comunidades | Una oficial por zona; verificación a petición a la administración | Avisar de comunidades cercanas al crear una; herramienta de fusión para admin; distintivo de verificada visible en todas partes |
| Strava | Su acuerdo de API solo permite mostrar los datos de una usuaria a ella misma; desarrolladores de nivel estándar necesitan suscripción; no se admiten intermediarios | Ningún dato importado de Strava se muestra a otras usuarias (ni feeds, ni rankings, ni totales de comunidad calculados con esos datos). Conexión directa, sin plataformas intermediarias |
| Escala | Beta con 20–30 usuarias | Métricas en números absolutos. Prioridad: densidad en Vigo antes de expandir. Las pantallas deben funcionar bien con muy poco contenido |

## 5. Modelo de dominio

Entidades conceptuales y sus campos. Mapear contra el esquema actual: reutilizar lo que exista, añadir lo que falte, y marcar lo que sobre. `?` = opcional.

```yaml
Quedada:
  titulo: texto
  tipo: salida_abierta | entreno_comunidad | carrera | evento | privada
  organizadora: { tipo: usuaria | comunidad, id }   # comunidad => la creadora es miembro
  comunidad_id?: id                                # contexto aunque la organice una usuaria
  inicio: fecha-hora con zona horaria               # siempre con año
  duracion_estimada_min?: entero                     # sustituye a "Termina (opcional)"; se puede derivar de distancia y ritmo
  recurrencia?: { frecuencia: semanal, dias: [..], hasta? }
  punto: { nombre, lat, lng, ciudad }                # obligatorio para publicar
  punto_visibilidad: exacto | aproximado             # por defecto: exacto si comunidad verificada, aproximado si usuaria
  distancia_km: número                              # obligatorio (en carrera/evento: lista de distancias)
  nivel: principiante | medio | avanzado | todos     # obligatorio
  ritmo_min_km?: { desde, hasta }                    # p. ej. 6:30-7:00
  terreno: asfalto | pista | trail | mixto           # obligatorio
  desnivel_m?: entero
  plazas_max?: entero                                # vacío = sin límite
  nadie_se_queda_atras: booleano
  ruta?: { url (Strava/Komoot/Wikiloc) | gpx }
  enlace_externo?: url                               # inscripción de una carrera
  descripcion?: texto
  estado: borrador | publicada | cancelada | celebrada
  # derivados: n_apuntadas, plazas_libres, chat_id, album

Asistencia:
  usuaria_id, quedada_id
  estado: voy | puede_que_si | lista_espera | cancelada
  distancia_elegida?: número                         # en carreras con varias distancias
  fue?: { confirmado: booleano, fuente: manual | strava, fecha }

Comunidad:
  nombre, foto
  zona: { centro: {lat, lng}, radio_m, ciudad, pais }  # el círculo del mapa
  dias_habituales?: texto o lista                      # "martes 19:30, domingos 9:00"
  niveles: lista
  verificada: booleano
  roles: capitana | miembro
  abierta: booleano                                    # cerrada => la capitana acepta
  # derivados: n_miembros, quedadas_ultimos_30_dias, proxima_quedada

PeticionComunidad:          # "Asaltamontes en mi ciudad"
  ciudad, pais, solicitantes: [usuaria_id], candidata_capitana?: usuaria_id, estado

Perfil (añadir a la usuaria):
  ciudad, comunidad_principal?
  nivel: empezando | 5-10km | media_o_mas | trail
  ritmo_habitual?: min/km
  distancias_favoritas?, terreno_favorito?
  objetivo?: texto                                     # "mi primera 10K"
  privado: booleano
  # derivados públicos: quedadas_asistidas, comunidades, logros

Publicacion:
  tipo: foto_texto | recuerdo_quedada | logro | pregunta
  quedada_id?: id                                      # obligatorio en recuerdo_quedada
  autora: usuaria | comunidad
  # las quedadas NO son publicaciones; el feed las muestra como tarjeta propia

Actividad:                  # existe solo para logros y retos; no genera feed
  usuaria_id, fecha, distancia_km, tiempo?, fuente: manual | strava, quedada_id?
  visibilidad: privada                                 # siempre; lo público es el logro, no la actividad

Logro:   { codigo, usuaria_id, fecha, quedada_id? }      # catálogo fijo en código
Reto:    { ambito: app | comunidad, comunidad_id?, titulo, metrica: quedadas_celebradas | quedadas_asistidas | km_registrados_manual | completadas, objetivo, inicio, fin }
ParticipacionReto: { reto_id, usuaria_id, completado: booleano, fecha? }

Chat:    { tipo: quedada | privado, ref_id }            # se elimina el chat general de comunidad
Reporte: { objeto: quedada | perfil | publicacion | mensaje, id, motivo, autora }
```

Reglas de estado de la quedada:

- No se puede publicar sin `punto` con coordenadas, `distancia_km`, `nivel` y `terreno`. Sin eso queda en borrador. "Por definir" no es un valor válido de `punto`.
- Pasa a `celebrada` automáticamente al terminar la duración estimada (o a las 3 h si no hay). Ese cambio dispara la pregunta "¿Fuiste?" a las apuntadas con estado `voy`.
- Al cancelar, se notifica a todas las apuntadas y la quedada sigue visible como cancelada hasta su fecha.
- Si `plazas_max` se alcanza, nuevas apuntadas entran en `lista_espera` y suben solas al liberarse plaza.

## 6. Especificación por funcionalidad

Cada criterio lleva un código para poder citarlo en issues y commits.

### 6.1 Crear una quedada

**Historia:** como capitana de Asaltamontes Vigo, quiero crear "Escaleras + trote 25 min" en menos de 30 segundos y que mis compañeras se enteren sin tener que escribir un post.

- **Q-1** El botón central "+ Crear" abre un menú cuya primera opción es Quedada.
- **Q-2** El formulario muestra a la vista: título, organizadora (yo o una de mis comunidades), tipo, fecha y hora, punto en mapa, distancia, nivel, ritmo, terreno, plazas y casilla "Nadie se queda atrás". Desnivel, ruta, descripción y recurrencia van en una sección secundaria visible (no un "Más opciones" escondido).
- **Q-3** El mapa del formulario se centra en la ubicación de la usuaria o en la zona de la comunidad elegida, nunca en todo el país.
- **Q-4** No se puede publicar sin los campos obligatorios del modelo; el botón indica qué falta. Se puede guardar como borrador.
- **Q-5** Opciones "Repetir la última" y "Duplicar" para crear rápido a partir de una quedada anterior.
- **Q-6** Recurrencia semanal: crea las próximas ocurrencias (p. ej. 4 semanas vista) como quedadas individuales enlazadas.
- **Q-7** Los tipos se explican con una línea: Salida abierta (cualquiera puede apuntarse), Entreno de comunidad, Carrera ("vamos juntas" a una carrera externa, con enlace de inscripción y varias distancias), Evento, Privada (solo por invitación o enlace).

### 6.2 Visibilidad de las quedadas (resuelve P1)

**Historia:** como usuaria, quiero ver las quedadas próximas sin buscarlas; como organizadora, no quiero tener que anunciarlas aparte.

- **V-1** Inicio empieza con la franja "Próximas cerca de ti": las quedadas de mis comunidades y las abiertas en mi zona, ordenadas por fecha. Si hay menos de 3 en 7 días, amplía a 14 días y a más radio.
- **V-2** Al publicarse una quedada, aparece en el feed de miembros de la comunidad y seguidoras de la organizadora como **tarjeta de quedada** (fecha, lugar, nivel, plazas, quién va, botón Voy). Vuelve a aparecer el día antes con "Mañana".
- **V-3** Notificación a las miembros de la comunidad al publicarse una quedada de esa comunidad (respetando preferencias).
- **V-4** La ficha de comunidad muestra la próxima quedada como primer elemento.
- **V-5** Cada quedada tiene un enlace público con vista previa para WhatsApp y redes (Open Graph: título, fecha, lugar, imagen). Abre la quedada en la web; si no hay sesión, permite ver la ficha y pide registrarse al pulsar Voy, y tras el registro completa el apuntado.
- **V-6** Métrica de control: número de quedadas que además se publican como post de texto. Objetivo: cero.

### 6.3 Ficha de quedada y apuntarse

**Historia:** como Lucía, nueva en Vigo, quiero saber si encajo antes de apuntarme y apuntarme con un toque.

- **A-1** La cabecera muestra: tipo, fecha con día de la semana y **año si no es el año en curso**, hora, distancia, nivel, ritmo, terreno, plazas libres y el distintivo "Nadie se queda atrás" si aplica.
- **A-2** Organizadora visible: "Quedada de Asaltamontes Vigo ✓" o "Quedada de Lucía".
- **A-3** Punto: exacto o zona aproximada (círculo) según `punto_visibilidad`; el exacto se revela al apuntarse.
- **A-4** Botón principal "Voy" (un toque); secundario "Puede que sí". Con plazas llenas: "Lista de espera". Apuntada: "Ya vas · Cancelar".
- **A-5** Al apuntarse, entra automáticamente en el chat de la quedada.
- **A-6** Recordatorios a las apuntadas: 24 h antes y 2 h antes, con el punto exacto y enlace a mapas.
- **A-7** Lista de asistentes con avatar y nivel; las que van por primera vez se marcan como "Primera quedada" para que el grupo las acoja.
- **A-8** Acciones: añadir al calendario, compartir enlace, reportar.

### 6.4 Después de la quedada

- **D-1** Al pasar a `celebrada`, las apuntadas reciben "¿Fuiste a \[quedada\]?" con Sí / No. Sí marca `fue.confirmado` (fuente manual).
- **D-2** Tras confirmar, se ofrece subir fotos al álbum de la quedada y registrar su marca (opcional).
- **D-3** La primera foto subida genera una publicación `recuerdo_quedada` en el feed: "9 Asaltamontes corrieron en Castrelos", con las fotos y las asistentes confirmadas.
- **D-4** El chat de la quedada se archiva 7 días después (lectura posible, no aparece en la bandeja).
- **D-5** La organizadora puede enviar un mensaje a todas las asistentes y "Repetir" la quedada.

### 6.5 Comunidades

**Historia:** como Marta, recién llegada a Madrid, quiero encontrar el grupo de mi zona, ver cuándo quedan y unirme.

- **C-1** Ficha, en este orden: próxima quedada (con Voy), zona, días habituales, niveles, capitanas, distintivo de verificada y "N quedadas en los últimos 30 días".
- **C-2** Pestañas: Quedadas · Muro · Miembros. El Muro reúne avisos de capitanas, tarjetas de quedada y álbumes. Se elimina la pestaña Publicaciones separada y el chat general.
- **C-3** Unirse con un toque si es abierta; solicitud si es cerrada. Al unirse, sus quedadas aparecen en Inicio.
- **C-4** Crear comunidad: antes de mostrar el formulario, el sistema busca comunidades en un radio (p. ej. 10 km) y las muestra: "Ya existe Asaltamontes Vigo a 2 km. ¿Quieres unirte?". Solo si la usuaria continúa, se crea.
- **C-5** Formulario de creación: nombre, zona en mapa (centro + radio), días habituales, niveles, abierta/cerrada. Reemplaza la gestión por mensaje privado con la administración.
- **C-6** Petición "Asaltamontes en mi ciudad" para zonas sin comunidad, con contador visible de solicitantes. La administración ve las peticiones en el panel.
- **C-7** Panel de administración: verificar comunidad y **fusionar** dos comunidades (miembros, quedadas y muro pasan a la que se conserva; la otra redirige).

### 6.6 Inicio

- **I-1** Orden fijo: (1) Mis próximas quedadas, franja horizontal con cuenta atrás, solo si tiene alguna; (2) Próximas cerca de ti (V-1); (3) Lo que ha pasado: recuerdos de quedada, logros y publicaciones de comunidades y personas que sigue, con tarjetas de quedada nuevas intercaladas.
- **I-2** Tipos de publicación al crear: Foto o texto · Logro · Pregunta. El recuerdo de quedada se crea desde la quedada (D-3), no desde aquí.
- **I-3** Con poco contenido, Inicio nunca queda vacío: muestra la comunidad más cercana, el reto activo de la app y "Crea la primera quedada de tu zona".
- **I-4** El permiso de notificaciones no se pide al abrir el feed por primera vez (ver N-3).

### 6.7 Explorar y mapa de comunidades

**Historia:** como usuaria, quiero abrir un mapa y ver al momento si hay mujeres corriendo cerca de mí.

- **E-1** Explorar sustituye a las pestañas Buscar y Quedadas. Pantalla principal: mapa; conmutador a lista. Filtros: fecha (con selector de calendario), distancia, nivel, terreno, "solo mis comunidades".
- **E-2** Zoom de país o región: burbujas por ciudad con número de comunidades y quedadas próximas.
- **E-3** Zoom de ciudad: cada comunidad es un círculo sobre su `zona`. La intensidad del color refleja `quedadas_ultimos_30_dias`, no el número de miembros. Las verificadas llevan distintivo.
- **E-4** Dentro del círculo, pines de las quedadas próximas con la fecha encima. Las de punto aproximado se dibujan como zona, no como pin.
- **E-5** Tocar un círculo abre una hoja inferior con la ficha resumida de la comunidad, próxima quedada y Unirme, sin salir del mapa. Tocar un pin, la tarjeta de la quedada con Voy.
- **E-6** Zonas sin comunidad: "¿Corres aquí? Pídela" (C-6), con el contador de solicitantes.
- **E-7** Todas las quedadas publicadas aparecen en el mapa (la validación de Q-4 lo garantiza). El contador "N quedadas en esta zona" debe coincidir con los pines visibles.
- **E-8** El mapa nunca muestra la ubicación de usuarias. Solo zonas de comunidad y puntos de quedada.
- **E-9** La búsqueda por texto (ciudad, comunidad, persona) vive en la barra superior de Explorar y devuelve comunidades y quedadas antes que personas.
- **E-10** Estilo: mapa vectorial con estilo propio de marca (ver sección 8), mantenible en PWA y migrable a nativo.

### 6.8 Perfil de corredora

- **P-1** Cabecera: foto, nombre, ciudad y comunidad principal, nivel, ritmo habitual, terreno favorito y objetivo actual.
- **P-2** Contadores visibles: quedadas asistidas, comunidades y logros. Seguidoras/siguiendo pasan a segundo plano (texto pequeño o dentro del perfil).
- **P-3** Pestañas: Recuerdos · Quedadas (próximas y pasadas; incluye "Organiza") · Logros.
- **P-4** Perfil privado como opción. Las solicitudes de seguimiento se gestionan en Notificaciones; se eliminan los botones "Solicitado" de las listas de seguidoras.
- **P-5** Si la usuaria conecta Strava, ve en su propio perfil un panel privado de progreso ("Solo tú lo ves"). Nunca visible para otras.

### 6.9 Mensajes

- **M-1** Dos tipos: chats de quedada y privados. Pestañas o filtro: Quedadas (solo activas) · Privados.
- **M-2** Las conversaciones sin mensajes no aparecen en la bandeja.
- **M-3** Mensajes de personas que la usuaria no sigue y con las que no comparte comunidad van a "Solicitudes de mensaje"; puede aceptar, ignorar o reportar.
- **M-4** Los chats generales de comunidad existentes se migran o archivan (confirmar con la persona; ver sección 7).

### 6.10 Carreras "vamos juntas" y relevos

- **R-1** Una carrera externa es una quedada de tipo `carrera`: fecha, lugar, distancias, enlace de inscripción. Asistencia = "Voy a correrla" con distancia elegida.
- **R-2** La ficha muestra cuántas Asaltamontes van y de qué comunidades, y permite crear desde ella quedadas asociadas ("Foto de familia en meta", "Reconocimiento del recorrido").
- **R-3** Para carreras por equipos (la carrera de relevos del club, equipos de 4): opción "Busco equipo" y "Nos falta una", con listado por ciudad y nivel para que las corredoras sin equipo se encuentren. Fase 3.

### 6.11 Logros y retos

Premian constancia y participación, nunca rendimiento. Sin rankings entre usuarias.

- **L-1** Catálogo inicial de logros: primera quedada, 5 / 10 / 25 quedadas, primera quedada organizada, 4 semanas seguidas con al menos una quedada, primera 5K / 10K / media registrada, primera carrera con Asaltamontes.
- **L-2** Al obtener un logro: aviso a la usuaria y opción de publicarlo como `logro` en el feed (no automático).
- **L-3** Registrar actividad manual: distancia, tiempo, fecha, foto opcional y quedada vinculada opcional. La actividad es siempre privada; solo alimenta logros y retos.
- **L-4** Retos de comunidad (los crea una capitana): métrica `quedadas_celebradas` ("15 quedadas en diciembre") o `completadas` ("que 10 miembros completen 50 km este mes"). Progreso visible para la comunidad como "8 de 15" o "6 de 10 lo han conseguido".
- **L-5** Retos de la app (los crea la administración): por ejemplo "Reto 8M: corre 8 km la semana del 8 de marzo". Cada usuaria ve su progreso; público solo "Completado".
- **L-6** Cuando haya Strava, sus actividades pueden marcar como completado un reto o logro de la propia usuaria. Ningún total ni progreso visible para otras se calcula con km de Strava.

### 6.12 Seguridad y moderación

- **S-1** Reportar disponible en quedadas, perfiles, publicaciones y mensajes, con motivo. Los reportes llegan al panel de administración.
- **S-2** Reglas de punto exacto de la sección 4 aplicadas en ficha, mapa, enlace público y vista previa de WhatsApp (la vista previa de una quedada personal no revela el punto exacto).
- **S-3** Una cuenta baneada desaparece de listas de asistentes y sus quedadas futuras se cancelan con aviso.
- **S-4** Texto visible en onboarding y en Explorar: "Nunca mostramos dónde estás. Solo dónde se queda."

### 6.13 Experiencia visual, creación y accesibilidad

Esta sección tiene el mismo peso que las funcionales: **una funcionalidad no está terminada si cumple la lógica pero no se entiende de un vistazo, no se usa cómodamente con el pulgar o no resulta agradable de ver.** Regla resumen: *se entiende en 3 segundos, se hace con una mano, da ganas de ir.*

**Leer de un vistazo**

- **UX-1** La **tarjeta de quedada** es el componente estrella y es el mismo en todas partes: Inicio, feed, mapa, comunidad, perfil y vista previa de WhatsApp. Estructura: bloque de fecha grande a la izquierda (día, mes y día de la semana; el bloque naranja "7 MAR" actual es buena base), título, fila de chips (distancia · nivel · terreno · ritmo), caras de quien va con "6 de 12" y botón Voy a la derecha. Debe poder decidirse si ir sin abrirla.
- **UX-2** Chips con icono y color consistentes para nivel y terreno, siempre con texto: nunca solo color.
- **UX-3** Fechas en lenguaje natural: "Mañana 9:30", "Este domingo", "En 3 días"; fecha completa con año cuando no es el año en curso.
- **UX-4** Personas antes que números: "Lucía y 5 más van", con sus caras; distintivo "Primera quedada" para las nuevas.
- **UX-5** Una acción principal por pantalla, visualmente dominante (Voy, Unirme, Publicar). Lo secundario, discreto.

**Crear sin esfuerzo**

- **UX-6** Crear quedada es un flujo guiado de 3 pasos (Qué y cuándo · Dónde · Cómo) con **vista previa en vivo de la tarjeta** tal como la verán las demás.
- **UX-7** Selección con chips, selectores y deslizadores (nivel, terreno, ritmo, plazas), no campos de texto libre. Valores por defecto inteligentes: comunidad principal, su franja habitual, último punto usado.
- **UX-8** Al publicar, pantalla de confirmación con la tarjeta final y "Compartir por WhatsApp" como acción destacada.
- **UX-9** El menú "+ Crear" muestra cada opción con icono y una línea que explica para qué sirve.

**Estados y respuesta**

- **UX-10** Estados vacíos con ilustración de marca, frase cálida y una acción ("Aún no hay quedadas cerca. ¿Creas la primera?"). Nunca un mensaje técnico ni una pantalla en blanco.
- **UX-11** Carga con esqueletos que tienen la forma del contenido (tarjetas), no un "Cargando…" en pantalla vacía.
- **UX-12** Confirmaciones con calidez y una microanimación breve: al pulsar Voy ("¡Te esperamos el domingo!"), al conseguir un logro. Respetar la preferencia del sistema de reducir movimiento.

**Identidad visual**

- **UX-13** Definir un sistema de diseño (tokens de color, tipografía, espaciado, radios, sombras y componentes base) **antes** de rediseñar pantallas, y aplicarlo a todo. Partir de los colores del logo: turquesa para acciones principales, naranja/amarillo para fecha y tiempo, pocos colores de estado.
- **UX-14** Jerarquía tipográfica clara con 3 o 4 tamaños como máximo; espaciado generoso; nada de pantallas abarrotadas.
- **UX-15** La foto de grupo es protagonista: recuerdos y álbumes a ancho completo, imágenes optimizadas. Un logo o un cartel nunca sustituye a la información estructurada de una quedada o carrera.
- **UX-16** El mapa (8.2) usa el mismo lenguaje visual que el resto de la app.
- **UX-17** Tono de los textos: cercano, motivador, sin jerga, dirigido a mujeres. Textos externalizados para poder traducirlos (hay comunidades en España y Portugal).

**Accesible y cómodo en la calle**

- **UX-18** Acciones principales en la mitad inferior de la pantalla, al alcance del pulgar. Zonas táctiles de al menos 44 × 44 px.
- **UX-19** La barra inferior lleva texto bajo cada icono (hoy son solo iconos).
- **UX-20** Contraste mínimo WCAG AA (4,5:1 en texto normal), texto que respeta el tamaño de letra del sistema, etiquetas accesibles en todos los iconos.
- **UX-21** "Modo hoy": el día de la quedada, su ficha muestra en grande hora, punto, "Cómo llegar" y chat, legible al sol y en movimiento.
- **UX-22** Rendimiento: primera pantalla útil rápida en 4G; sin saltos de contenido al cargar imágenes.

**Cómo se valida**

- **UX-23** Antes de implementar los componentes clave (tarjeta de quedada, flujo de creación, Explorar con mapa, ficha de comunidad), presentar propuesta visual (mockup o capturas) a la persona para validarla.
- **UX-24** Antes de cerrar cada fase, prueba con 3–5 usuarias de la beta, al menos una principiante: "encuentra una quedada para este domingo y apúntate" y "crea una quedada". Deben completarlo sin ayuda; se anotan tiempo y dudas, y lo que falle se corrige antes de pasar de fase.

## 7. Navegación, onboarding y qué eliminar

### 7.1 Barra de navegación

| Posición | Hoy | Nuevo | Contenido |
| --- | --- | --- | --- |
| 1 | Inicio | Inicio | 6.6 |
| 2 | Buscar | Explorar | Mapa + lista de comunidades y quedadas, búsqueda (6.7) |
| 3 | Quedadas | + Crear | Menú: Quedada (primera), Publicación, Logro, Pregunta |
| 4 | Comunidades | Mi comunidad | Entra en su comunidad principal; selector si tiene varias; si no tiene ninguna, la más cercana |
| 5 | Perfil | Perfil | 6.8, con "Mis quedadas" dentro |

Barra superior: notificaciones y mensajes. El "+" de la esquina superior izquierda desaparece (pasa a la barra inferior).

### 7.2 Onboarding

Objetivo: de la instalación a la primera quedada apuntada en menos de 2 minutos.

- **N-1** Entrada única: "Continuar con Google" o "Continuar con email" (sustituye a Iniciar sesión / Crear cuenta). Mensaje de bienvenida con la promesa de la sección 3, no "Conecta, comparte y crece".
- **N-2** Cuatro pasos: (1) dónde corres (ubicación o ciudad); (2) cómo corres (Estoy empezando · Corro 5–10 km · Preparo medias o más · Me gusta el trail; ritmo opcional); (3) qué buscas (compañía para salir · prepararme para una carrera · conocer gente en mi ciudad); (4) recomendación: comunidad más cercana y su próxima quedada apta para su nivel con botón Voy, o la petición de comunidad si no hay ninguna.
- **N-3** Permisos en contexto: notificaciones justo después del primer Voy ("¿Te avisamos 2 horas antes?"). En iPhone, antes de eso, invitación a añadir la PWA a la pantalla de inicio, porque sin ello no hay notificaciones.
- **N-4** Conectar Strava se ofrece después de su primera quedada confirmada, nunca en el registro.

### 7.3 Eliminar o fusionar

Confirmar con la persona antes de borrar código o datos. Donde haya datos, prever migración.

| Hoy | Cambio | Motivo |
| --- | --- | --- |
| Pestañas Buscar y Quedadas; vistas lista, calendario y mapa | Una pestaña Explorar (mapa + lista); el calendario pasa a filtro de fecha | Un único sitio para encontrar cosas |
| Chat general de comunidad | Eliminar; avisos al Muro, conversación práctica al chat de cada quedada | Tres canales con poca gente dejan conversaciones vacías |
| Pestaña Publicaciones de comunidad y posts en nombre de la comunidad | Muro único de comunidad | Pestañas vacías y posts que duplican quedadas |
| Campo "Tipo" sin explicar | Tipos de 6.1 con una línea de explicación | Que el campo ayude a decidir |
| "Termina (opcional)" | Duración estimada, derivable de distancia y ritmo | Un campo menos que nadie rellena |
| "Más opciones" plegado | Sección secundaria visible | Lo escondido no se rellena |
| Contadores seguidoras/siguiendo en primer plano | Quedadas asistidas, comunidades, logros | Decir si puedes correr con ella |
| Botones "Solicitado" en listas de seguidoras | Solicitudes en Notificaciones | Estado confuso |
| Iniciar sesión / Crear cuenta | Un solo camino de entrada | Un paso menos |
| Gestión de nuevas comunidades por mensaje privado con la admin | Formulario (C-5) y peticiones (C-6) | Escalable y sin duplicados |

## 8. Integraciones y plataforma

### 8.1 Strava

Restricciones (verificar el acuerdo de API vigente antes de implementar):

- Desde noviembre de 2024, una app de terceros solo puede mostrar los datos de actividad de Strava de una usuaria a esa misma usuaria ([Strava](https://support.strava.com/en-us/articles/15401608-api-agreement-update-how-data-appears-on-3rd-party-apps)).
- Desde junio de 2026, los desarrolladores de nivel estándar necesitan suscripción de Strava y no se admiten apps que pasen los datos por plataformas intermediarias ([TechRepublic](https://www.techrepublic.com/article/news-strava-api-scraping-crackdown/)).

Qué se construye (Fase 4):

- **ST-1** OAuth directo con Strava desde la PWA, con aviso al conectar: "Tus datos de Strava solo los ves tú".
- **ST-2** Emparejado: si la usuaria está apuntada a una quedada y tiene una actividad que empieza cerca de esa hora y ese punto, se le pregunta "¿Esta actividad fue la quedada de \[nombre\]?". Al confirmar, `fue.confirmado = true` con `fuente: strava`. Lo que ven las demás es que fue, porque ella lo confirmó; nunca la actividad.
- **ST-3** Panel privado de progreso en su perfil (km en quedadas, distancias, constancia).
- **ST-4** Las actividades importadas pueden completar logros y retos propios (L-6).
- **ST-5** Prohibido: feeds de actividades, rankings, totales de comunidad o cualquier dato de Strava visible para otra usuaria; usar datos de Strava para entrenar modelos.
- **ST-6** Respetar la desconexión: al desconectar, borrar tokens y datos importados.

Sin API (ya, Fases 1–3): enlace de ruta (Strava, Komoot, Wikiloc) o GPX en la quedada, "¿Fuiste?" manual, registro manual de actividad y enlace al club de Strava de la comunidad como enlace externo.

### 8.2 Mapa

- Hoy: Leaflet con teselas raster de OpenStreetMap.
- Objetivo: mapa vectorial con estilo propio (por ejemplo MapLibre GL JS con un estilo de marca; alternativas comerciales válidas si el equipo lo prefiere). Colores de marca, relieve suave para comunidades de monte, círculos de comunidad y burbujas de agrupación.
- Requisitos: funciona en navegador móvil con buen rendimiento; atribución de OpenStreetMap visible; el mismo estilo es reutilizable en nativo.
- Geocodificación para el selector de punto y la búsqueda de ciudad.

### 8.3 PWA

- Notificaciones web push: en iPhone solo funcionan con la PWA añadida a la pantalla de inicio. De ahí N-3.
- Enlaces públicos de quedada con metadatos Open Graph renderizados en servidor, para que WhatsApp muestre la vista previa (V-5).
- "Añadir al calendario" mediante archivo .ics.
- Apple Salud, Health Connect y Garmin quedan para la app nativa (Fase 5).

## 9. Plan por fases, criterios de salida y métricas

Cada fase se da por terminada cuando cumple sus criterios de aceptación y su criterio de salida. No empezar una fase sin confirmar la anterior con la persona.

| Fase | Objetivo | Incluye | Criterio de salida |
| --- | --- | --- | --- |
| 1. La quedada en el centro | Que una quedada se vea y se entienda sola | Q-1 a Q-5, Q-7 · V-1, V-2, V-4, V-5, V-6 · A-1 a A-5, A-8 · corrección de P3 (año, mapa, calendario) · C-1, C-2, C-7 y fusión de las comunidades de Vigo · M-1, M-2 · S-1, S-2 · sistema de diseño y UX-1 a UX-13, UX-18 a UX-20, UX-23 · eliminaciones de 7.3 que afectan a quedadas, chat y comunidad | Una quedada semanal fija en Vigo durante 4 semanas seguidas, con 3 o más asistentes cada vez y sin ningún post de texto que la duplique; prueba UX-24 superada |
| 2. Explorar y llegar | Que una usuaria nueva encuentre y se apunte sola | E-1 a E-10 (mapa vectorial) · N-1 a N-3 · I-1 a I-4 · A-6, A-7 · D-1 a D-5 · C-3 a C-6 · P-1 a P-4 · M-3, M-4 · Q-6 · S-3, S-4 · resto de 6.13 · resto de 7.3 | Al menos la mitad de las usuarias nuevas del periodo se apunta a una quedada en sus primeros 7 días |
| 3. Logros, retos y carreras | Motivos para volver cada semana | L-1 a L-5 · R-1 a R-3 | Al menos un reto de comunidad completado y una carrera externa con varias Asaltamontes apuntadas desde la app |
| 4. Strava | Cerrar el ciclo sin esfuerzo y dar progreso personal | ST-1 a ST-6 · L-6 · P-5 · N-4 | Emparejado actividad–quedada funcionando y revisado contra el acuerdo de API |
| 5. App nativa | Integraciones de salud | Apple Salud, Health Connect, Garmin | A definir |

**Métrica principal:** mujeres distintas que asisten (con `fue.confirmado`) a una quedada cada semana. En beta, en números absolutos.

| Métrica de apoyo | Qué indica |
| --- | --- |
| Usuarias nuevas que se apuntan a una quedada en 7 días | Onboarding y Explorar funcionan |
| Usuarias que van a una segunda quedada en 30 días | Hábito |
| Quedadas publicadas por semana y cuántas tienen 3 o más asistentes | Uso por organizadoras y masa crítica |
| Quedadas que además se repiten como post de texto | Visibilidad (objetivo: cero) |
| Apuntadas por origen (Inicio, feed, mapa, notificación, enlace compartido) | Qué superficie trae asistencia |
| Registros que llegan desde un enlace de quedada | Captación vía WhatsApp |
| Comunidades con 2 o más quedadas al mes | Red de ciudades viva |

**Eventos a instrumentar** (Fase 1, para alimentar el panel de administración): `quedada_publicada` (organizadora usuaria/comunidad, tipo, campos opcionales rellenados) · `quedada_vista` (origen) · `asistencia_cambiada` (estado, origen) · `fue_confirmado` (fuente) · `foto_quedada_subida` · `enlace_quedada_compartido` · `enlace_quedada_abierto` (con o sin sesión) · `registro_desde_enlace` · `comunidad_unida` · `comunidad_creada` · `aviso_duplicado_mostrado` (y si se unió a la existente) · `onboarding_paso` · `reporte_creado`. Más adelante: `logro_obtenido`, `reto_completado`, `strava_conectado`.

## 10. Preguntas abiertas y fuentes

Preguntas que no bloquean la Fase 1, pero que conviene confirmar con la persona cuando toque:

- [ ] Regla de punto exacto (sección 4): ¿se confirma como está o se prefiere otra?
- [ ] Chats generales de comunidad existentes: ¿se migran mensajes al Muro, se archivan en solo lectura o se borran?
- [ ] ¿Quién puede crear retos de comunidad: solo capitanas o cualquier miembro?
- [ ] Radio para avisar de comunidades cercanas al crear una (propuesta: 10 km) y radio por defecto de "Próximas cerca de ti".
- [ ] Proveedor de mapa vectorial y de geocodificación (coste y límites de uso).
- [ ] Nombre definitivo de la comunidad de Vigo tras la fusión.

Si durante el análisis de diferencias aparece algo que este brief no cubre, aplica los principios de la sección 3 y pregunta antes de decidir algo que afecte a lo que ven las usuarias.

**Fuentes**

- Recorrido grabado de la app (30 nov 2026) y respuestas del equipo en la misma fecha.
- [Strava — actualización del acuerdo de API y visualización de datos en apps de terceros](https://support.strava.com/en-us/articles/15401608-api-agreement-update-how-data-appears-on-3rd-party-apps)
- [TechRepublic — cambios de la API de Strava, junio 2026](https://www.techrepublic.com/article/news-strava-api-scraping-crackdown/)
- [Reglamento de la carrera Asaltamontes Female 2026](https://api.321go.es/Uploads/PDF/Reglamento/134291346208768137.pdf)
