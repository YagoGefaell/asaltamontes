# BUG-93 — Textos legales desactualizados: responsable, contacto, Google Fonts y casilla de privacidad

- **Estado:** resuelto
- **Severidad:** media
- **Confianza:** confirmado
- **Área:** frontend/legal
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-03, revisión de los textos legales con Yago

## Dónde
`frontend/src/features/legal/legalDocuments.js`, `frontend/src/features/legal/TermsCheckbox.jsx`

## Qué pasa
- La responsable del tratamiento es la asociación Asaltamontes Female (CIF G13821590), no Yago como persona física (D-028). Yago desarrolla y aloja la app por encargo suyo (encargado del tratamiento).
- El correo de contacto seguía como marcador; ya existe: `asaltamontesfemaleclub@gmail.com`.
- Privacidad y cookies decían que Google Fonts recibe la IP, pero Inter está autoalojada desde T26b.
- La casilla del registro hacía «aceptar» la política de privacidad, como si el tratamiento se basara en el consentimiento, cuando la base es la ejecución del servicio. La privacidad se informa: «he leído».
- Las normas no prohibían de forma explícita las colaboraciones pagadas de usuarias con marcas (D-028).

## Cómo reproducir
Abrir `/legal/privacidad` y `/legal/cookies`, y la casilla de `/register`.

## Arreglo propuesto
Corregir los textos, añadir la norma, cambiar la casilla y subir `TERMS_VERSION` a `2026-11-03` en el front y el back. La marca de borrador se mantiene.
