# BUG-197 — Editar perfil navega a «/me» como si se hubiera guardado aunque el servidor rechace los cambios

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/perfil
- **Tarea que lo resuelve:** PR `fix/BUG-197-198-200-profile-session-usernames`
- **Detectado:** 2026-12-17, bug hunt user + frontend-auth (Claude)

## Dónde
- `frontend/src/features/users/hooks/UserProfileProvider.jsx:24-33` (`updateUserProfile`: `catch { return null }`).
- `frontend/src/pages/settings/EditProfile.jsx:112-139` (`await updateUserProfile(payload)` sin mirar el resultado; el `catch` hace `JSON.parse(err.message)`).
- `frontend/src/features/users/services/users.service.js:17-24` (rehace el error con solo `error.message`, perdiendo `error.errors`).

## Qué pasa
`updateUserProfile` se traga cualquier error y devuelve `null`, así que `handleSubmit` nunca entra en su `catch`: siempre llama a `navigate("/me")`. Si el servidor responde 409 («Username ya registrado»), 400 (bio de más de 500, ciudad de menos de 2 caracteres) o hay un fallo de red, la usuaria vuelve a su perfil sin el cambio y sin ningún mensaje. Los errores por campo (`fullNameError`, `usernameError`...) son código muerto: además, aunque la excepción llegara, `err.message` es el `detail` en texto plano (el primer error), no un JSON, y el `JSON.parse` falla. Casos concretos: elegir un username ocupado; vaciar «Tu zona» (la ciudad vacía da 400 en `validateProfileChange`, y la zona solo se borra con `DELETE /me/zone`, que no tiene botón).

## Cómo reproducir
Editar perfil, poner el username de otra usuaria y pulsar «Guardar cambios»: se navega a `/me` y el username no cambió, sin error. Test: mock de `updateUserProfileRequest` que rechace con `status 409` y `errors.username`; esperar el mensaje bajo el campo y que no se navegue.

## Arreglo propuesto
Que `updateUserProfile` relance el error (los demás consumidores, `PrivacySettings`, `DmPolicySettings`, `EventVisibilitySettings`, comprueban el valor devuelto: adaptarlos o añadir una variante que lance) y que `updateUserProfileRequest` conserve `status` y `errors`. En `EditProfile` pintar `err.errors.<campo>` y no navegar si falla. Decidir cómo se quita la zona desde el formulario (llamar a `DELETE /me/zone` cuando se vacía).
