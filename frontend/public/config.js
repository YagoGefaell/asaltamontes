// Valores por defecto (vacíos): en el contenedor, nginx sustituye este fichero al arrancar (T47a).
// No lo precachea el service worker (pwa.config.js) y nginx lo sirve con `Cache-Control: no-store`.
window.__APP_CONFIG__ = {};
