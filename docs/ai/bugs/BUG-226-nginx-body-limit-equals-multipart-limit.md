# BUG-226 — nginx corta con 413 HTML una subida que el backend aceptaría (10 MB exactos)

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** infra
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de infra (lectura de código)

## Dónde
`frontend/nginx.conf:27` (`client_max_body_size 10m`) frente a `backend/src/main/resources/application.properties:128-129` (`max-file-size=10MB`, `max-request-size=11MB`)

## Qué pasa
El backend admite un fichero de hasta 10 MB y una petición de hasta 11 MB, pero nginx limita el cuerpo completo a 10 MB, multipart incluido. Un fichero de entre ~10 MB menos la cabecera multipart y 10 MB pasaría la validación de la app y nginx lo rechaza antes con un 413 en HTML, sin el JSON de error que la UI sabe mostrar. Además el 11 MB de `max-request-size` nunca se alcanza, así que los dos límites están desalineados.

## Cómo reproducir
`curl -F file=@<imagen de 10485000 bytes>` a un endpoint de subida a través de nginx: 413 de nginx. Comprobar antes si el front reduce la imagen antes de subir (si siempre lo hace, queda en cosmético).

## Arreglo propuesto
`client_max_body_size 12m` (algo por encima de `max-request-size`) para que el rechazo lo haga siempre el backend con su error JSON; o bajar `max-file-size` a 9MB.
