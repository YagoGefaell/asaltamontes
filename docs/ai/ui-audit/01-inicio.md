# Inicio

Capturas a 390 px claro, datos de demo.

### I-1 · Inicio no pone la quedada en el centro · Gusto · M · impacto alto
**Problema.** Habitual (`demo`): cabecera con tres iconos, una tarjeta «¿Fuiste a …?» y un muro de publicaciones solo de texto; ninguna quedada. Nueva (`lucia.trail`): una línea gris «Ve las quedadas de tu zona · Usar mi ubicación» y una fila «Usuarias para seguir» con tres botones «Solicitar» teal; el 60 % de la pantalla queda vacío. El brief (la quedada en el centro) no se nota al abrir la app.
**Captura.** ![habitual](img/inicio-habitual.png) ![nueva](img/inicio-nueva.png)
**Propuesta.** Primer bloque «Próximas quedadas» (las tuyas primero, luego las de tu zona) con la tarjeta ya existente; si no hay ninguna, un vacío con un solo enlace a «Crear quedada» o «Ver quedadas». «Usuarias para seguir» baja debajo y pasa a una sola fila de `UserCard` sin botón fuerte. Para la zona, en vez del texto suelto «Usar mi ubicación», pedirla dentro del propio bloque cuando esté vacío.

### I-2 · Tres botones «Solicitar» teal compiten en una pantalla vacía · Gusto · S · impacto bajo
Ver I-1: en la fila de sugerencias cada tarjeta lleva su botón principal; con perfiles privados pone «Solicitar», que sin contexto no dice qué se solicita. Propuesta: botón secundario (contorno) y texto «Seguir» (o «Pedir seguir» si es privada).

### I-3 · Tarjeta «¿Fuiste a …?» con el título cortado · Gusto · S · impacto bajo
La pregunta se trunca («Tirada larga Mont…») y deja Sí/No muy juntos. Propuesta: dos líneas, título completo, botones debajo; o quitarla de Inicio si la notificación «¿Fuiste a…?» ya cubre lo mismo (redundancia con Notificaciones).
