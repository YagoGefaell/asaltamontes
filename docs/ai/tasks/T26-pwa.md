# T26 — PWA instalable

- **Estado:** en curso (T26a, T26b y T26c hechas; T26d pendiente, depende de T07c)
- **Fase:** 4 — Demo privada
- **Depende de:** T07c (demo pública en el VPS con HTTPS, D-029) solo para **probar la instalación y el service worker fuera de `localhost`**; el código no depende de T07 (T07a/T07b ya están hechas)
- **Rama sugerida:** `feat/T26a-pwa-manifest` (y `T26b`, `T26c`, `T26d`)
- **Cierra bugs:** —
- **Tamaño:** M → se divide en 4 sub-PRs (ver abajo)
- **Spec:** refinada (2026-11-02)

## Objetivo
Que las testers (50–100 en la demo) instalen la app en el móvil como si fuera nativa, sin tiendas, y que la app se vea y se sienta bien instalada (pantalla completa, safe areas, teclado del chat). El service worker se limita a lo imprescindible: **no es una app offline**, es una app instalable que arranca rápido.

## Contexto (estado actual, `main` a 2026-11-02)
- `frontend/public/` solo tiene `favicon.png`. `index.html` no tiene `manifest`, `theme-color`, `apple-touch-icon` ni `viewport-fit=cover`; el `<link rel="icon">` apunta a `/public/favicon.png` (ruta incorrecta en el build, se corrige en T26a). Tipografía Inter cargada desde Google Fonts (origen externo).
- `vite.config.js`: solo `@vitejs/plugin-react-swc`; sin `vite-plugin-pwa`. No hay service worker en `src/`.
- `frontend/nginx.conf` (T07a): `/assets/*` inmutable 1 año, `index.html` con `no-cache`, `/api/`, `/auth/`, `/ws-asaltamontes` y `/media/` en el mismo origen. Cualquier fichero nuevo en la raíz (`sw.js`, `manifest.webmanifest`, `registerSW.js`) cae en el `location /` de la SPA: hay que darle cabeceras de caché propias.
- Fotos de publicaciones (T23d1, PR #181): URL firmada con caducidad (`?e=...&s=...`) bajo `/media/post-image/`, `Cache-Control: private, max-age=3600` (era 300 hasta el 2026-11-05) para que una foto retirada deje de verse como mucho en una hora. Un service worker que las cachee rompería esa garantía de privacidad.
- HTTPS (D-013): hoy el servidor es solo HTTP en la LAN. Un service worker y la instalación completa (Android Chrome, iOS Add to Home Screen) exigen **contexto seguro**; solo `localhost` está exento. T07c (Tailscale + `tailscale serve`) es de Yago.

## Principios del service worker (prudente)
1. **Solo precache del shell estático** (HTML de entrada, JS/CSS con hash, iconos, manifest, fuente Inter si se autoaloja). Nada más se cachea por defecto.
2. **Nunca** interceptar ni cachear: `/api/**`, `/auth/**`, `/ws-asaltamontes`, `/actuator/**`, `/media/**` (en particular `/media/post-image/` con firma), ni ninguna petición no-GET. Se declara explícitamente con `navigateFallbackDenylist` y sin `runtimeCaching`: esas peticiones van a la red tal cual (y su `Cache-Control` manda).
3. **Sin `NetworkFirst` para la API** (la spec original lo proponía): guarda copias de respuestas autenticadas en Cache Storage, que persisten tras cerrar sesión y en dispositivos compartidos. Sin red, la app muestra un estado "Sin conexión" claro en lugar de datos viejos.
4. `registerType: 'prompt'` (no `autoUpdate`): al haber versión nueva se muestra un aviso "Hay una versión nueva · Actualizar"; no se recarga la pantalla mientras alguien escribe en el chat.
5. Kill switch: se documenta cómo desactivar el SW (publicar un `sw.js` que se desregistra) por si una versión sale mal. Cerrar sesión no necesita limpiar nada porque no hay datos privados en caché.
6. `index.html` sigue siendo `no-cache` y `sw.js` también (si no, el navegador tarda en ver actualizaciones).

## División en sub-PRs

### T26a — Manifest, iconos y metadatos (frontend + nginx) · independiente de T07c
**Estado: hecho.** Desviación: manifest estático en `public/manifest.webmanifest` en vez de `vite-plugin-pwa` (sin SW no aporta nada; T26b puede migrarlo al plugin). Iconos con `sharp` (`npm run icons`), PROVISIONALES a partir de `logo01.png`.
**Alcance**
- `vite-plugin-pwa` instalado solo para generar el manifest (sin SW todavía; `injectRegister: false`). Manifest: `name` "Asaltamontes Female", `short_name` "Asaltamontes", `lang: es`, `start_url: /`, `scope: /`, `id: /`, `display: standalone`, `orientation: portrait`, `theme_color` y `background_color` salidos de los tokens de `DESIGN.md` (más `<meta name="theme-color" media="(prefers-color-scheme: dark)">`).
- Iconos: 192 y 512 `any`, 512 `maskable` (zona segura 80 %), `apple-touch-icon` 180×180, favicon corregido (`/favicon.png`). Generados a partir del logo actual con un script reproducible (resultado versionado en `frontend/public/`).
- `index.html`: `<link rel="manifest">`, `theme-color`, `apple-touch-icon`, `apple-mobile-web-app-capable`/`mobile-web-app-capable`, `apple-mobile-web-app-title`, `apple-mobile-web-app-status-bar-style`, `viewport-fit=cover`, `lang="es"`.
- nginx: `manifest.webmanifest` con tipo `application/manifest+json` y `no-cache`; iconos con caché moderada.

**Criterios de aceptación**
- [ ] Chrome DevTools > Application > Manifest sin errores ni avisos (en `localhost`).
- [ ] Iconos correctos en Android (maskable sin recortes feos) y en iOS (sin fondo negro por transparencia).
- [ ] El favicon carga en producción (no 404).

**Tests**: Vitest que valida la config/manifest (campos obligatorios, iconos existentes en `public/`); `npm run build` genera los ficheros en `dist/`; comprobación manual con DevTools.

### T26b — Service worker prudente y aviso de actualización (frontend + nginx) · código independiente; verificación real tras T07c
**Estado: hecho** (código; la prueba en modo avión/instalación real queda para T26d, con HTTPS). Desviaciones: el manifest se queda estático en `public/` (`manifest: false`; migrarlo no simplificaba nada); la config del plugin vive en `frontend/pwa.config.js` (testeable); sin pantalla «Sin conexión» propia: al ser SPA, el shell abre y una franja informa; añadido `VITE_PWA_KILL_SWITCH` (`selfDestroying`) y build args `PWA_DISABLED`/`PWA_KILL_SWITCH` en compose. Revisión de seguridad: kill switch con prioridad sobre `disable`; el kill switch y los despliegues críticos no llegan a pestañas abiertas hasta la siguiente comprobación (cada hora, al volver a primer plano o al recargar). Aviso y franja sobre la barra inferior (no son toast). Respuestas a las preguntas abiertas: se siguieron las recomendaciones 2 (Inter autoalojada), 4 (aviso con botón) y 5 (shell + «Sin conexión»).
**Alcance**
- `vite-plugin-pwa` con `generateSW`, `registerType: 'prompt'`, `workbox.globPatterns` limitado a `**/*.{js,css,html,svg,png,woff2}`, `navigateFallback: '/index.html'` con `navigateFallbackDenylist: [/^\/api\//, /^\/auth\//, /^\/ws-asaltamontes/, /^\/actuator\//, /^\/media\//]`, `cleanupOutdatedCaches` y **sin `runtimeCaching`**. Desactivable con `VITE_PWA_DISABLED=true` y desactivado en `dev`.
- Hook `usePwaUpdate` + aviso "Nueva versión disponible" con los componentes de T29 (sin pantalla nueva); banner "Sin conexión" sencillo (`navigator.onLine`).
- Fuente Inter autoalojada (`@fontsource/inter`, 400–700 latin): el shell funciona sin Google y no se envía la IP de las usuarias a un tercero. Si no se hace, `fonts.gstatic.com` queda fuera del SW.
- nginx: `location = /sw.js` (y `workbox-*.js`) con `Cache-Control: no-cache`.

**Criterios de aceptación**
- [ ] Tras instalar y cargar una vez, la app abre el shell en modo avión (muestra "Sin conexión", no datos).
- [ ] En Cache Storage solo hay entradas del precache (ninguna de `/api`, `/auth`, `/media`).
- [ ] Una foto con URL firmada se vuelve a pedir a la red tras `max-age=3600` (el SW no la intercepta).
- [ ] Desplegar una versión nueva muestra el aviso; al aceptar se recarga y el SW nuevo toma el control; al rechazar no se pierde lo que se está escribiendo.
- [ ] Con `VITE_PWA_DISABLED=true` no se emite `sw.js`.

**Tests**: Vitest del hook de actualización (mock de `virtual:pwa-register`) y del banner offline; test que inspecciona `dist/sw.js` o la config y falla si aparece `runtimeCaching` o reglas de caché para `/api`, `/auth`, `/media` (red de seguridad frente a regresiones); prueba manual en dos pasos (instalar, desplegar, actualizar) descrita en la PR.

### T26c — Revisión mobile e instalación guiada (frontend) · independiente de T07c
**Estado: hecho** (código, commit `7d7d35a`: safe areas, `useVisualViewport` para el chat, hoja «Instalar app» con detección de plataforma y tests en `features/pwa/pwa.test.jsx`). La comprobación con teclado y en iPhone/Android reales queda para T26d, con HTTPS.

**Alcance**
- Safe areas iOS (`env(safe-area-inset-*)`) en barra inferior, cabecera y compositor del chat; `100dvh` en lugar de `100vh`; teclado sobre el input del chat (`visualViewport`) sin saltos de layout; objetivos táctiles ≥ 44×44 px; `overscroll-behavior` en el chat. Respeta `DESIGN.md` y pasa `/ui-review` (390 y 360 px, claro y oscuro).
- Hoja "Instalar app" en Ajustes con detección de plataforma: Android/Chrome usa `beforeinstallprompt` (botón "Instalar"); iOS Safari muestra pasos ("Compartir > Añadir a pantalla de inicio", debe ser Safari); escritorio indica el icono de instalar. Se oculta en `display-mode: standalone`.

**Criterios de aceptación**
- [ ] En iPhone (Safari) y Android (Chrome) el chat se usa con el teclado abierto sin que el compositor quede tapado.
- [ ] Sin scroll horizontal a 360 px; ningún elemento interactivo < 44 px en Home, Chat, Comunidades y Ajustes.
- [ ] La hoja "Instalar app" muestra el contenido correcto en las tres plataformas y desaparece si ya está instalada.

**Tests**: Vitest/RTL de la detección de plataforma (user-agent y `matchMedia` mockeados), del botón `beforeinstallprompt` y de que se oculta en standalone; capturas `/ui-review` en la PR.

### T26d — Verificación en dispositivos y Lighthouse (docs + ajustes menores) · **depende de T07c**
**Alcance**: informe Lighthouse en Home y Chat sobre la build de producción servida por nginx con HTTPS; instalación real en al menos un iPhone y un Android; ajustes menores que salgan (sin funcionalidades nuevas). Sin T07c solo se puede hacer la parte de `localhost`.

**Criterios de aceptación**
- [ ] Lighthouse Performance, Accessibility y Best Practices ≥ 90 en Home y Chat (móvil). Si Performance no llega por la Pi, se documenta la causa y se acuerda el umbral con Yago.
- [ ] Checklist de instalación (Android Chrome, iOS Safari, escritorio Chrome/Edge) marcada con fecha y dispositivo en la PR.
- [ ] README documenta cómo instalar, actualizar y desactivar el SW.

## Fuera de alcance
- Modo offline con datos, sincronización en segundo plano y cola de mensajes sin conexión.
- Notificaciones push (Web Push/VAPID): tarea futura sobre T18; en iOS exige PWA instalada, iOS ≥ 16.4 y HTTPS.
- Publicar en tiendas (TWA/Capacitor).
- Rediseñar pantallas más allá de safe areas y tamaños táctiles (T29).

## Dependencias y orden
T26a y T26c se pueden hacer ya y en paralelo; T26b después de T26a (comparten plugin); T26d al final y **bloqueada por T07c**. Sin HTTPS el SW no se registra fuera de `localhost`: T26a–c se prueban en `localhost` y la verificación en móviles reales queda para T26d. Interacción con T23d1/#181: la regla "nunca `/media/**`" de T26b protege la caducidad de las URLs firmadas; si #181 cambia las rutas, actualizar la denylist.

## Riesgos
- **Caché obsoleta tras un deploy** (usuarias con versión vieja y API nueva): mitigado con `prompt`, `no-cache` en `sw.js`/`index.html` y `cleanupOutdatedCaches`. La API cae ~15 s al recrear el backend (T07a): el cliente debe tolerarlo.
- **Fuga de datos privados en Cache Storage / dispositivos compartidos**: mitigado con "sin runtimeCaching" y el test de red de seguridad.
- **iOS**: almacenamiento del PWA aislado de Safari (hay que iniciar sesión dentro del PWA), WebSocket que se corta en segundo plano (T11 reconecta; verificar), sin `beforeinstallprompt`, caché purgada tras semanas sin uso. Documentarlo en la hoja de instalación.
- **Hostname de Tailscale**: el origen instalado queda ligado al nombre `*.ts.net`; si cambia hay que reinstalar y se pierden cookie y SW. Fijarlo antes de pedir a las testers que instalen.
- **Cookie `Secure`** (T03): al pasar a HTTPS hay que activarla (parte de T07c); comprobar el refresh dentro del PWA instalado.
- Lighthouse en la Pi puede dar Performance bajo por CPU/red, no por el código.

## Preguntas abiertas para Yago
1. **HTTPS (T07c)**: ¿Tailscale confirmado para las testers? Sin HTTPS no hay SW ni instalación completa. *Recomendación*: sí, Tailscale + `tailscale serve`, fijando el hostname MagicDNS antes de la demo (las testers necesitan la app de Tailscale: fricción a valorar en T25). mkcert no sirve para móviles de terceros.
2. **¿Autoalojar la fuente Inter?** *Recomendación*: sí (`@fontsource/inter`): privacidad y shell autosuficiente.
3. **Logo y colores**: ¿hay logo vectorial definitivo y `theme_color`? *Recomendación*: partir de `favicon.png` y los tokens de `DESIGN.md`; reemplazar cuando haya logo.
4. **Actualización**: ¿aviso con botón o recarga automática? *Recomendación*: aviso, para no perder lo escrito en el chat.
5. **Offline**: ¿basta con "shell + Sin conexión"? *Recomendación*: sí; datos offline y push, tareas posteriores.
6. **Umbral Lighthouse** en la Pi: ¿≥ 90 estricto o documentar si el cuello es el hardware? *Recomendación*: ≥ 90 en Accessibility/Best Practices/PWA y Performance orientativo.
