# T131 — Cambiar el idioma de la aplicación (español e inglés, base para más)

- **Estado:** en curso (T131a y T131c hechas; T131b parte 2 en curso)
- **Fase:** 7 — idiomas
- **Depende de:** — (mejor después del bloque 6: T124–T128 tocan textos de las mismas pantallas)
- **Rama sugerida:** `feat/T131a-i18n-base`, `feat/T131b-i18n-screens`, `feat/T131c-i18n-server`
- **Cierra bugs:** —
- **Tamaño:** L (tres PRs: T131a base y ajustes, T131b resto de pantallas, T131c servidor)

## Objetivo
Pedido por Yago el 2026-12-22: poder cambiar el idioma de la aplicación, con al menos lo básico. Hoy todo el texto está escrito a mano en español dentro de los componentes (D-011), así que añadir un idioma exige sacar los textos a diccionarios. Esta tarea deja esa base, un selector en Ajustes y el inglés completo en las pantallas de uso diario. Añadir otro idioma después (p. ej. gallego) debe ser solo traducir un archivo.

## Contexto
- **Frontend:** ~207 componentes `.jsx` (sin tests) con los textos en línea; ninguna librería de i18n. Unos 18 archivos formatean fechas y números con `toLocale*`/`Intl` y `es-ES` fijo (p. ej. `features/events/utils/eventFormat.js`, `features/messages/utils/messageDates.js`). Textos fuera de componentes: `features/notifications/utils/notificationText.js`, `utils/validation.js`, `pages/settings/dmPolicyOptions.js`, `eventVisibilityOptions.js`, `features/events/utils/eventFormat.js` (`EVENT_TYPES`). `index.html` tiene `lang="es"`.
- **Ajustes:** `pages/settings/SettingsMenu.jsx` y pantallas hermanas (`PrivacySettings`, `NotificationSettings`…), modelo para la nueva.
- **Servidor:** los mensajes de error para la usuaria salen en español desde las excepciones de dominio (`common/exceptions`, ~376 `new …Exception("…")`) y la app los muestra tal cual (precedente BUG-046, T123). Los textos de push se montan en `push/service/PushContentFactory.java`. El correo va por `infrastructure/mail/`. No hay `MessageSource` ni `messages.properties`.
- **Usuaria:** `user/domain/UserAccount.java` / `UserProfile.java`. Sin campo de idioma.
- **Textos legales** (`features/legal/legalDocuments.js`, `infoDocuments.js`, `TERMS_VERSION`): en español con valor jurídico.

## Decisión (D-084, sustituye a D-011 solo en lo de la interfaz)
Yago mergeó la ficha (#588) sin responder a las preguntas: se aplica la propuesta y queda como D-084 en `DECISIONS.md`.
1. La interfaz admite varios idiomas; **español** es el idioma por defecto y el de referencia (los textos nuevos se escriben primero en español). Código, identificadores, commits y `docs/ai/` siguen como en D-011.
2. Idiomas de esta tarea: **español e inglés**. Más idiomas, cuando Yago los pida, como un archivo de traducción más.
3. **Idioma inicial:** el del navegador si es uno de los admitidos; si no, español. La elección en Ajustes manda sobre el navegador y se guarda en la cuenta (para que el servidor escriba push y correos en ese idioma) y en `localStorage` (para las pantallas sin sesión).
4. Los textos legales se quedan en español en todos los idiomas, con una línea que lo diga en inglés, hasta tener una traducción revisada.
5. El contenido de las usuarias (publicaciones, nombres de quedadas, mensajes) no se traduce.

## Alcance
### T131a — Base y Ajustes (frontend + columna de idioma)
- Librería: **`i18next` + `react-i18next`** (plurales, interpolación, carga perezosa por idioma). Alternativa si Yago prefiere no añadir dependencias: un `t()` propio sobre JSON con `Intl.PluralRules`. Diccionarios en `frontend/src/i18n/{es,en}.json`, claves por pantalla (`settings.language.title`).
- `index.html` y `<html lang>` siguen al idioma elegido.
- Fechas y números: una utilidad (`shared/utils/locale.js`) que da el locale activo a `Intl`; sustituir los `es-ES` fijos.
- **Ajustes → Idioma:** fila nueva en `SettingsMenu` («Idioma · Español») que abre una lista de opción única con el nombre de cada idioma en su propio idioma («Español», «English»). Cambia al momento, sin recargar.
- Persistencia en la cuenta: migración Flyway (`/new-migration`) con `user_profile.locale varchar(8) not null default 'es'` (o en `user_account`, lo que encaje con el resto de preferencias); `GET /api/users/me` lo devuelve y el endpoint de ajustes existente lo cambia (validar contra la lista de admitidos). Sin endpoint nuevo si el de preferencias ya vale.
- Pantallas traducidas en esta PR: navegación (barra inferior, cabeceras), acceso (login, registro, recuperar contraseña), Ajustes y `validation.js`.
- Un test o script que falle si una clave existe en `es.json` y no en `en.json` (o al revés).
- **Hecho en T131a (cómo quedó):**
  - `frontend/src/i18n/index.js` (init, `LANGUAGES`, `setLanguage`, idioma inicial), `i18n/locale.js` (`intlLocale()`: `es-ES` / `en-GB`, día antes que mes y reloj de 24 h), `i18n/i18n.test.js` (claves y variables iguales en los dos diccionarios). Los dos diccionarios van en el bundle (son pequeños; la carga perezosa, si crecen).
  - Columna `user_profiles.locale` **nullable** (V72), no `not null default 'es'`: con un valor por defecto, cada cuenta existente impondría el español a quien tiene el navegador en inglés. `null` = no ha elegido: cada dispositivo sigue a su navegador y el servidor (T131c) usará español. Lista de admitidos en `user/domain/SupportedLocales.java`; otro valor es 400 («Idioma no disponible»). Sin CHECK en BD, para que añadir un idioma no sea una migración. También sale en la exportación de datos.
  - Traducido: barra inferior y hoja «Crear», `PageHeader` y `SettingsLayout` (atrás), títulos de todas las pantallas de Ajustes, acceso (`Access`, `Login`, `Register`, `ForgotPassword`, `ResetPassword`, formularios, aviso de cookies, enlaces legales y casilla de términos), `validation.js`, `Button` (cargando) e `Input` (mostrar contraseña), y de Ajustes: menú, Idioma, Privacidad (y sus tres pantallas), Seguridad, Cambiar email, Cambiar contraseña y Descargar mis datos. En la página legal, una línea en inglés dice que el texto solo está en español.
  - Fechas y números: `intlLocale()` sustituye los `es-ES` fijos y el locale del navegador en eventos, mensajes, comunidades, Ajustes y cuenta eliminada. Quedan fuera `EventForm.jsx` (PR #590 abierta) y el panel de administración (fuera de alcance).
### T131b — Resto de pantallas (frontend)
- Inicio, Quedadas (lista, calendario, ficha, crear/editar), Mensajes (incluidas solicitudes), Comunidades, Perfil, Buscar/Explorar, Notificaciones (`notificationText.js`), avisos y estados vacíos.
- Lo que T131a dejó de Ajustes y acceso: Editar perfil, Notificaciones (y Comprobar los avisos), Crear contraseña, Eliminar cuenta (y la vuelta de Google), Verificar email (`VerifyEmailPanel`, `VerifyEmail`, `VerifyEmailRequired`), Instalar app, Versión de la app, Enviar feedback, `RegisterFromGoogle`, `ConfirmEmailChange`, `AccountDeleted`, y el `es` fijo de `EventForm.jsx`.
- Puede dividirse en varias PRs por dominio si pasa de ~1 día. El panel de administración queda fuera.
- **Dividida en dos partes.** Parte 1 (`feat/T131b-i18n-screens`) hecha:
  - Mensajes: lista, chat, solicitudes de T130, crear grupo e info del grupo, mensajes de sistema (`systemMessage.js`), `groupSubtitle.js`, `messageDates.js` («Hoy», «Ayer»), mensaje eliminado, aviso dentro de la app, errores del proveedor de conversaciones y de silenciar.
  - Notificaciones: pantalla, solicitudes de seguimiento (fila, pantalla y fila de cada solicitud), `notificationText.js` (textos, plurales, `formatAge` y nombres de los interruptores), `notificationSections.js`.
  - Buscar/Explorar: pestañas, recientes, resultados, vacío, mosaico y visor, fila de comunidad.
  - Ajustes y acceso que dejó T131a: Editar perfil, Notificaciones y Comprobar los avisos (con `pushDiagnosis.js`, `usePushPermission.js`, `webPush.js`), Crear contraseña, Eliminar cuenta y la vuelta de Google, Verificar email (`VerifyEmailPanel`, `VerifyEmail`, `VerifyEmailRequired`), Instalar app, Versión de la app, Enviar feedback, `RegisterFromGoogle`, `ConfirmEmailChange`, `AccountDeleted`.
  - Compartidos que salen en esas pantallas (los valores por defecto, sin cambiar a quien ya pasa su texto): `LoadMore`, `RowsSkeleton`, `ConfirmSheet`, `OverflowMenu`, `SearchField`, `ImageUploader`/`AvatarUploader` y los errores de `media.service.js`, `VerifiedBadge`, `UserCard`, `ProfileFollowButton`/`FollowUserButton`, `CommunityJoinButton`, `CommunityRequestButton`, y `formatWait` de `communityErrors.js`.
  - El aviso «Podrás escribir más cuando acepte tu mensaje» lo manda también el servidor (en español hasta T131c): Mensajes lo compara con los dos textos para no mostrarlo dos veces.
- **Parte 2 (pendiente):** Inicio, Quedadas (calendario, mapa, ficha, crear/editar, `EventForm.jsx` con su `es` fijo, `eventFormat.js` `EVENT_TYPES`), Comunidades (y el resto de `communityErrorMessage`), Perfil, publicaciones (`PostCard`, comentarios, crear publicación), denuncias, `PushPermissionCard` de Inicio, `ConnectionNotice` (lo toca T127) y lo que quede de avisos y estados vacíos.
### T131c — Servidor
- Errores para la usuaria: `MessageSource` de Spring con `messages_es.properties` / `messages_en.properties` y `Accept-Language` (el front lo envía desde `lib/api-client.js` con el idioma activo). Las excepciones de dominio pasan una clave en lugar del texto; el manejador global resuelve el texto. Hacerlo por dominios, sin tocar el diseño de la autenticación (D-012): en `auth` solo cambia de dónde sale el texto; el mensaje de acceso sigue sin distinguir usuaria inexistente de contraseña mala (pasar `security-reviewer`).
- Push y correos: `PushContentFactory` y las plantillas de correo usan el `locale` guardado de la destinataria.
- **Hecho en T131c parte 1 (cómo quedó):**
  - Textos en `backend/src/main/resources/messages.properties` (**español**, el de referencia y el que sale por defecto; no hay `messages_es.properties` aparte) y `messages_en.properties`. `ServerMessagesTest` falla si una clave o un `{0}` está en un idioma y no en el otro, o si un texto con argumentos lleva una comilla sin doblar (pasa por `MessageFormat`). Añadir un idioma: su `messages_<código>.properties` y el código en `SupportedLocales`.
  - `common/i18n/ServerMessages` (estático, sin inyección: lo usan excepciones, filtros y componentes) resuelve el texto y el idioma: el de una petición sale de `Accept-Language` entre los admitidos (otro idioma o ninguno → español); el de un push o un correo, de `user_profiles.locale` (null → español). `infrastructure/config/LocaleConfig` registra ese mismo criterio como `LocaleResolver` de Spring, que es el que usan los mensajes de Bean Validation escritos como `{clave}`. `spring.messages.fallback-to-system-locale=false` para que una traducción que falte salga en español y no en el idioma de la JVM.
  - Excepciones de dominio: las bases (`BadRequest`, `Conflict`, `Forbidden`, `NotFound`, `PayloadTooLarge`, `TooManyRequests`, `InvalidToken`) heredan de `LocalizedException` y aceptan, además del texto de siempre, una `MessageKey` (`new BadRequestException(MessageKey.of("user.locale.unsupported"))`). `getMessage()` sigue en español (logs y tests); `GlobalExceptionHandler` escribe el texto en el idioma de la petición. Las excepciones que aún se crean con texto lo devuelven igual en cualquier idioma, así que se puede seguir dominio a dominio sin romper nada. `MultipleFieldConflictException.of(Map<campo, MessageKey>)` hace lo mismo con los errores por campo.
  - Pasado a claves: textos propios del manejador global y de Spring Security (`SecurityProblemHandler`, motivos de `JwtAuthFilter`, límite de `AuthRateLimitFilter`), `auth` (servicios, invitaciones, DTOs), `user` (servicios, `UserValidator`, `UserFieldRules`, DTOs, exportación), las excepciones fijas de `common/exceptions` (acceso, email sin verificar, registro con Google, términos, invitación, límite de quedadas abiertas), los push (`PushContentFactory` + `PushDispatcher`, que lee el idioma de cada destinataria) y los correos de cuenta (`AccountEmails`, también la fecha de eliminación). El español es idéntico al de antes (comprobado comparando la salida con la versión anterior para todos los tipos de push y todos los correos).
  - D-012: en `auth` solo cambia de dónde sale el texto; el acceso sigue con un único mensaje para usuaria inexistente y contraseña mala (`ServerLanguageIT` lo comprueba en inglés).
  - Frontend: `lib/api-client.js` manda `Accept-Language` con `currentLanguage()` de `i18n/index.js`.
- **Parte 2 (planificada):** los demás dominios siguen con el texto en español en la excepción (sale igual en inglés): `event` (~92 textos y ~57 mensajes de validación de DTOs, incluido `IncompleteEventException` con sus «Falta: …»), `community` (~76 y ~39), `message` (~42, también los errores por WebSocket/STOMP y `WebSocketJwtInterceptor`), `media`, `post`, `notification`, `report`, `feedback`, los mensajes de `infrastructure/google`, el aviso de prueba de push (`PushTestService`), `AlreadyFollowingException`/`SelfFollowException`/`UserNotFoundException` (hoy con textos técnicos) y los nombres de campo del 400 genérico de validación. Mismo patrón: `MessageKey.of(...)` en la excepción, `{clave}` en las anotaciones y la clave en los dos `.properties`. El panel de administración sigue fuera.
- **Hecho en T131c parte 2 (cómo quedó):** con esto T131c queda completa.
  - Pasado a claves, con el mismo patrón: `event`, `community` (y zonas), `message`, `media`, `post`, `notification`, `report`, `feedback`, `push` (dispositivos y `RegisterPushDeviceRequest`), `infrastructure/google`, los límites de `UserActionLimiter`, los motivos de `WebSocketJwtInterceptor` y el cursor de `common/pagination`. Unas 300 claves nuevas en los dos `.properties`. Los textos que se pasaban como constante (`NOT_FOUND`, `ARCHIVED`…) son ahora `MessageKey`; `MessageRequestService.AWAITING_ACCEPTANCE` sigue como texto en español para los tests y el error va por clave.
  - Los números de los textos (límites, segundos, días) van como texto (`String.valueOf`) para que `MessageFormat` no les ponga separador de miles: el español sale idéntico. Lo que escribe la usuaria (slug, username, nombre de campo) va siempre como argumento, nunca como plantilla.
  - `IncompleteEventException`: el mapa lleva la clave de cada campo que falta (`event.missing.*`) y el manejador escribe «Falta: …» / «Missing: …» y los textos por campo en el idioma de la petición.
  - Aviso de prueba de push (`PushTestService`): el aviso y la respuesta van en el idioma de la petición (el de la app desde la que se pulsa el botón).
  - **STOMP:** un frame no lleva `Accept-Language`, así que `ChatController` escribe los errores de `/user/queue/errors` en el idioma guardado de la usuaria (`UserProfileRepository.findLocale`; null o cualquier fallo → español), como los push. Los errores del CONNECT (`WebSocketJwtInterceptor`, `StompErrorHandler`) siguen en español: aún no hay usuaria con idioma.
  - Las validaciones que se hacen a mano (`UpdateEventReader`, `UpdateGroupReader`) usan el `Validator` de Spring, que ya resuelve `{clave}` con el idioma de la petición.
  - Tests: `ServerLanguageDomainsIT` (un error por dominio con `Accept-Language: en` y sin cabecera, también un mensaje de formulario y uno con argumento y comillas) y `ChatErrorsIT` (errores STOMP en inglés con el idioma guardado).
  - **Se queda como estaba, a propósito:** `AlreadyFollowingException`, `SelfFollowException` y `UserNotFoundException` (textos técnicos en inglés o «Ya sigues al usuario: x»: traducirlos cambiaría lo que sale hoy en español), el `detail` «One or more fields are invalid» del 400 genérico de validación (en inglés en los dos idiomas; los textos por campo sí se traducen), los motivos de cancelación guardados en la quedada («Retirada por la moderación»…), los mensajes de sistema de los grupos (se guardan en el chat y los traduce el front por tipo), `PublicEventPage` (página pública sin sesión) y el panel de administración.
### Infra / BD
- La migración de T131a. Nada más.

## Fuera de alcance
- Traducir los textos legales (requiere revisión jurídica).
- El panel de administración y los mensajes de moderación internos.
- Traducir contenido de usuarias.
- Idiomas distintos de español e inglés (se añaden después con otro archivo).
- Detectar el idioma por IP o región.

## Criterios de aceptación
- [ ] En Ajustes → Idioma se elige «English» y la interfaz cambia al momento, sin recargar; al volver a entrar sigue en inglés, también en otro dispositivo con la misma cuenta.
- [ ] Sin sesión, la app sale en el idioma del navegador (si es inglés) o en español.
- [ ] Fechas («Este domingo», horas, meses del calendario) y plurales salen bien en los dos idiomas.
- [ ] `<html lang>` coincide con el idioma activo.
- [ ] No queda texto visible en español en inglés en las pantallas del alcance de cada PR (salvo legales y contenido de usuarias).
- [ ] Los errores del servidor y los push salen en el idioma de la usuaria (T131c).
- [ ] El español se ve exactamente igual que antes (mismos textos).
- [ ] Ningún texto se sale a lo ancho en inglés a 360 px (el inglés suele ser más corto, pero no siempre).

## Tests requeridos
- T131a: test del selector de idioma (cambia los textos y `lang`), del idioma inicial (navegador / guardado / por defecto), de la utilidad de locale; IT del campo `locale` en `/api/users/me` y de que rechaza un idioma no admitido; comprobación de claves iguales en `es.json` y `en.json`.
- T131b: los tests existentes siguen pasando en español (el idioma de los tests es `es`); un test por dominio que monte una pantalla en inglés.
- T131c: IT de un error de dominio con `Accept-Language: en` y sin cabecera (español); test de `PushContentFactory` en inglés.
- `/ui-review` de Ajustes → Idioma y de las pantallas tocadas en inglés, 390 y 360 px, claro y oscuro.

## Preguntas para Yago (sin respuesta al mergear #588: se aplicó la propuesta)
1. ¿Español e inglés bastan para «los básicos», o quieres también **gallego** desde el principio (la demo está en Santiago)?
2. ¿Te vale `i18next` como dependencia, o prefieres el `t()` propio sin librerías?
3. ¿Los textos legales se quedan en español con un aviso en inglés (propuesta) o hace falta traducirlos ya?
4. ¿Push y correos en el idioma de la usuaria (T131c) entran ahora o basta con la interfaz?

## Notas y riesgos
- Es el cambio más extenso de la app en número de archivos: conviene hacerlo con pocas PRs abiertas a la vez y después del bloque 6 para no chocar con T124–T128.
- Los tests actuales buscan textos en español (`getByText('…')`): fijar `es` en el setup de vitest para que no cambien.
- El tono de la app (femenino, cercano, frases cortas) también vale en inglés; los plurales y el género los resuelven los diccionarios, no el código.
- `TERMS_VERSION` no cambia por traducir la interfaz.
