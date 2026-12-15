# BUG-173 — «Crear cuenta» e «Iniciar sesión» son `span` clicables: no se llega con teclado ni lector de pantalla

- **Estado:** resuelto (PR `fix/BUG-171-keyboard-reachable-rows`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/auth
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-15, durante T60c (lectura de código)

## Dónde
- `frontend/src/pages/access/Login.jsx` (`<span … onClick={handleRegisterRedirect}>Crear cuenta</span>`)
- `frontend/src/pages/access/Register.jsx` (`<span … onClick={handleLoginRedirect}>Iniciar sesión</span>`)

## Qué pasa
El paso entre login y registro es un `span` con `onClick` y estilo en línea, sin `role`, sin `tabIndex` y sin teclado. Con teclado o lector de pantalla no se puede cambiar de página (UX-20), y la zona táctil es la del texto, menor de 44 px.

## Cómo reproducir
En `/login`, recorrer con Tab: el foco nunca llega a «Crear cuenta».

## Arreglo propuesto
`<Link to="/register" state={keepReturnTo(state)}>` (y su simétrico en el registro), con la clase del enlace de «¿Olvidaste tu contraseña?» y la zona de 44 px. Los tests de `Login.test.jsx` y `Register.test.jsx` pasan a buscarlo por rol `link`.
