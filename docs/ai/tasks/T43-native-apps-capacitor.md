# T43 — Apps nativas de App Store y Google Play con Capacitor

- **Estado:** pendiente (a futuro: **no empieza hasta que Yago dé la beta por validada**)
- **Fase:** Apps de tienda (después de la beta)
- **Depende de:** T42 (push y `PushSender`), beta validada por Yago
- **Rama sugerida:** a definir al refinar (🔍)
- **Cierra bugs:** —
- **Tamaño:** L (dividir al refinar)
- **Origen:** Yago, 2026-11-09. Decisión en `DECISIONS.md` D-035

## Objetivo
Publicar Asaltamontes en App Store y Google Play con una experiencia más nativa que la PWA: push fiable sin tener que instalar desde Safari, teclado sin la barra de formulario de iOS y acceso a funciones del sistema. Todo con el **mismo frontend React**, sin reescribirlo.

## Contexto
- La PWA (T26) y Web Push (T42) cubren la beta. Limitaciones que motivan esta tarea:
  - iOS pone encima del teclado, en todos los campos, la barra de Safari con flechas ↑ ↓ y «Listo». En una web no se puede quitar; en Capacitor sí: `@capacitor/keyboard` → `Keyboard.setAccessoryBarVisible({ isVisible: false })`.
  - En iPhone, Web Push exige instalar la PWA desde Safari y su entrega es menos fiable.
  - Sin presencia en las tiendas, la app es más difícil de encontrar y de instalar para usuarias poco técnicas.
- Capacitor mete la build de Vite (`frontend/dist`) en un WebView dentro de proyectos nativos `ios/` y `android/`, y da acceso a APIs nativas con plugins.

## Alcance (alto nivel, a refinar)
- **Proyecto Capacitor** en `frontend/` (o `mobile/`, se decide al refinar): `capacitor.config`, proyectos `ios/` y `android/` versionados, scripts de build y sincronización.
- **Plataforma en el frontend:** detección de plataforma (`Capacitor.isNativePlatform()`) para desactivar en nativo el service worker, la hoja «Instalar app» y Web Push; resolver la URL de la API (en nativo no hay mismo origen) y revisar CORS, cookies (`SameSite`/`Secure`) y el login con Google (OAuth en WebView: flujo nativo o navegador del sistema). **Toca autenticación: proponer el cambio y esperar el OK de Yago (D-012)**.
- **Push nativo:** `@capacitor/push-notifications`; implementaciones de `PushSender` para APNs y FCM (o FCM para ambos); `channel` en `push_subscriptions`. La lógica de qué y cuándo enviar (T42b) no cambia.
- **Plugins nativos mínimos:** `keyboard` (sin barra de accesorios, modo de redimensionado), `status-bar`, `splash-screen`, `app` (botón atrás de Android, enlaces que abren la app), `share`, `haptics`; cámara/galería si mejora la subida de fotos frente al `<input type="file">`.
- **Enlaces universales / App Links** para que `app.asaltamontesfemale.com/...` abra la app si está instalada (ficheros `apple-app-site-association` y `assetlinks.json` en el dominio).
- **CI:** build firmada de Android (AAB) y de iOS (requiere runner macOS: GitHub-hosted o servicio aparte; la Pi no puede compilar iOS).
- **Tiendas:** fichas, capturas, política de privacidad y etiquetas de privacidad de Apple y Google, clasificación por edad, cuenta de prueba para la revisión de Apple, beta en TestFlight y prueba interna de Google Play antes de publicar.

## Parte de Yago (no la hace el agente)
- Cuentas: **Apple Developer Program (99 $/año)** y **Google Play Console (25 $ una vez)**, preferiblemente a nombre de la asociación.
- Certificados y claves de firma (Apple, keystore de Android, clave APNs/proyecto Firebase). Se guardan fuera del repo.
- Envío a revisión y respuesta a los revisores.

## Fuera de alcance
- Reescribir la interfaz en React Native o en nativo puro (descartado en D-035).
- Funcionalidades nuevas de producto: las apps hacen lo mismo que la web.

## Criterios de aceptación (borrador)
- [ ] La app se instala desde TestFlight y desde la prueba interna de Google Play, inicia sesión (email y Google) y funciona como la PWA.
- [ ] En iPhone no aparece la barra ↑ ↓ «Listo» sobre el teclado y el compositor del chat queda pegado al teclado sin saltos.
- [ ] Push nativo con la app cerrada en iOS y Android, con las mismas reglas que T42.
- [ ] Los enlaces del dominio abren la app si está instalada.
- [ ] La web y la PWA siguen funcionando igual.

## Notas y riesgos
- **Revisión de Apple (guideline 4.2, funcionalidad mínima):** las apps que son «solo una web envuelta» pueden ser rechazadas. Se mitiga con push nativo, compartir, cámara y una experiencia cuidada.
- Las actualizaciones del frontend en las apps requieren nueva versión en las tiendas (o un sistema de actualización en caliente que respete las normas de Apple). Decidir al refinar.
- Login con Google dentro de un WebView está bloqueado por Google: hay que usar el flujo nativo o el navegador del sistema. Es el punto más delicado y toca auth (D-012, `security-reviewer`).
- Mantenimiento: versiones de Xcode/SDK de Android y requisitos de las tiendas cambian cada año.
