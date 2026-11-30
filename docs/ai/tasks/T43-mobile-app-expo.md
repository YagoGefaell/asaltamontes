# T43 — App móvil con React Native (Expo)

- **Estado:** **En pausa (D-051, 2026-11-30)**: la PWA vuelve a ser la plataforma activa hasta cerrar la Fase Q1; al cerrarla se decide si se retoma. Antes: pendiente (empieza cuando la demo esté lanzada con la PWA, D-037)
- **Fase:** App móvil nativa y beta
- **Depende de:** T44 (autenticación para clientes móviles) para el acceso; T42a–b (dispositivos y envío de push) para los avisos
- **Rama sugerida:** `feat/T43a-mobile-scaffold`, `feat/T43b-mobile-auth`… (una PR por pantalla o flujo; a definir al refinar 🔍)
- **Cierra bugs:** —
- **Tamaño:** L (muchas PRs pequeñas, por fases)
- **Origen:** Yago, 2026-11-09. Decisión en `DECISIONS.md` D-037 (sustituye a la antigua T43 con Capacitor, D-035)

## Objetivo
Una app nativa de verdad para iPhone y Android, publicada en App Store y Google Play, que sustituya a la PWA como forma principal de usar Asaltamontes. Debe tener teclado y campos nativos (sin la barra ↑ ↓ «Listo» de Safari), push fiable sin instalar nada desde Safari, gestos, listas fluidas y mapa nativo.

## Contexto
- El backend no cambia de arquitectura: REST (`/api`, `/auth`) y STOMP (`/ws-asaltamontes`, token en el `CONNECT` con `WebSocketJwtInterceptor`).
- La PWA (`frontend/`) sigue en producción durante todo el proceso y solo recibe arreglos (D-037). Cuando la app la iguale, se congela y la web queda en lo mínimo (D-037 punto 5).
- Se puede reutilizar del frontend: la capa de servicios (`features/*/services`), `lib/api-client.js` (adaptado a almacenamiento seguro y sin cookies), las claves e invalidaciones de TanStack Query (`lib/query/`), validaciones y textos. **No** se reutilizan componentes ni CSS.
- `docs/ai/DESIGN.md` describe la web; al refinar, se añade una sección (o un `DESIGN_MOBILE.md`) con los patrones nativos equivalentes.

## Decisiones técnicas (propuesta, se confirman al refinar)
- **Repo:** carpeta `mobile/` en el mismo repositorio (el contrato de la API y los cambios de backend van en la misma revisión). Si compartir código con `frontend/` merece la pena, un paquete `shared/` con servicios y claves de consulta. Se decide en la fase 0.
- **Expo** (SDK estable más reciente al empezar, versión fija), **Expo Router** (navegación por archivos y enlaces profundos), **TypeScript** o JS (alinearse con lo que decida Yago; el frontend actual es JS).
- **Datos:** TanStack Query (D-031, mismas reglas: lo que puede tener contenido nuevo se refresca siempre al volver a la app).
- **Sesión:** tokens en `expo-secure-store` (T44); nada de cookies.
- **Push:** `expo-notifications` + registro del dispositivo en `/api/push/devices` (T42a).
- **Mapa:** `react-native-maps` (en lugar de Leaflet). Revisar si los mapas de Apple y Google cumplen D-005 o hay que usar tiles OSM.
- **Imágenes:** `expo-image-picker` + subida a la API de media existente (T17), con las URLs firmadas de T23d.
- **Build y publicación:** EAS Build (iOS sin Mac), EAS Submit, EAS Update para arreglos de JS. CI: lint y tests de `mobile/` en GitHub Actions; las builds firmadas van por EAS, no por la Pi.
- **Tests:** Jest + React Native Testing Library; pruebas de extremo a extremo (Maestro) solo para los flujos críticos (acceso, enviar un mensaje).

## Fases (cada una en varias PRs pequeñas)
0. **Base:** proyecto Expo, navegación (pestañas equivalentes a la barra inferior de la web), tema claro/oscuro, cliente de API, CI, builds de desarrollo.
1. **Acceso:** login (email y Google nativo), registro con código de invitación y términos (D-036), «olvidé mi contraseña» (abre la web o pantalla propia), verificación de email, cierre de sesión.
2. **Chat:** lista de conversaciones, conversación con historial paginado, enviar/borrar/menú del mensaje, STOMP con reconexión (T11), grupos, chats de comunidad y quedada, modo solo moderación (T37).
3. **Notificaciones y push:** lista de notificaciones (T40), push con apertura de la pantalla correcta, ajustes de avisos (T42d).
4. **Testers:** TestFlight y prueba interna de Google Play para las testers de la demo. **Hito: app con las testers.**
5. **Quedadas:** lista, detalle con mapa, apuntarse/lista de espera, crear y editar, .ics/recordatorios.
6. **Comunidades y feed:** Inicio, comunidades, muro, publicaciones con fotos, comentarios, búsqueda y recomendaciones (T32).
7. **Resto:** perfil propio y ajeno, seguir/solicitudes, bloqueos, denunciar, Ajustes completos (privacidad, seguridad, descargar datos, eliminar cuenta, feedback).
8. **Tiendas:** enlaces universales y App Links (ficheros en el dominio), fichas, capturas, etiquetas de privacidad, clasificación por edad, cuenta de prueba para la revisión de Apple y publicación. **Hito: PWA congelada.**

El panel de administración y moderación **no** se porta: se queda en la web (D-037).

## Parte de Yago (no la hace el agente)
- Cuentas: **Apple Developer Program (99 $/año)**, **Google Play Console (25 $ una vez)**, preferiblemente a nombre de la asociación, y cuenta de **Expo** (plan gratuito al empezar).
- Clientes OAuth de Google para iOS y Android, credenciales de firma (las gestiona EAS) y, si se elige FCM directo en T42b, el proyecto de Firebase.
- Alta de testers en TestFlight y en la prueba interna de Google Play; envío a revisión y respuesta a los revisores.

## Fuera de alcance
- Panel de administración y moderación en la app.
- Funcionalidades nuevas de producto que la web no tenga: la app replica la web y, a partir del hito de PWA congelada, las novedades van solo a la app.

## Criterios de aceptación (por hito)
- [ ] **App con las testers:** se instala desde TestFlight y desde la prueba interna de Google Play; acceso (email y Google), chat completo y notificaciones con push funcionan en iPhone y Android reales; sin la barra ↑ ↓ «Listo» y el compositor del chat queda pegado al teclado.
- [ ] **PWA congelada:** la app cubre todo lo que hace la PWA salvo el panel de administración; publicada en las dos tiendas; los enlaces del dominio abren la app si está instalada.
- [ ] La PWA y la web siguen funcionando durante todo el proceso.

## Notas y riesgos
- **Volumen de revisión:** muchas pantallas. PRs pequeñas, una por pantalla o flujo, en el orden de las fases, para que Yago pueda revisarlas.
- **Doble mantenimiento** mientras conviven la app y la PWA: los cambios de API deben servir a las dos; la PWA solo recibe arreglos.
- **Login con Google nativo** y el registro en dos pasos (D-036) dependen de T44. Es la parte más delicada.
- Las versiones de Expo, Xcode y el SDK de Android, y los requisitos de las tiendas, cambian cada año: actualizar el SDK de Expo al menos una vez al año.
