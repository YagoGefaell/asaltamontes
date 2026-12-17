# Mensajes y chat

### M-1 · La lista mezcla DM, grupos y chats de quedada sin distinguirlos · Gusto · S · impacto medio
**Problema.** Todas las filas tienen avatar de inicial turquesa. Las de quedada no muestran hora ni último mensaje («Abre la conversación»), y las de DM aparecen con el `username` (`alba.montes`) mientras Buscar y los perfiles muestran el nombre (Alba Pereira).
**Captura.** ![mensajes](img/mensajes.png)
**Propuesta.** Icono pequeño (calendario) en el avatar de chat de quedada; ocultar «Abre la conversación» (mostrar la fecha de la quedada en su lugar); usar el nombre completo como título de DM y el `@username` como segunda línea.

### M-2 · Cabecera del DM repite el nombre · Gusto · S · impacto bajo
`alba.montes` / `@alba.montes`: título y subtítulo iguales. Con el nombre completo de M-1 desaparece la redundancia.

### M-3 · Chat de quedada: subtítulo «Demo» y vacío con «@» · Bug (BUG-204) + Gusto · S
**Captura.** ![chat quedada](img/chat-quedada.png)
La cabecera dice «Cuestas en Castrelos» / «Demo» (¿quién es Demo?) y el vacío «Empieza la conversación con @Cuestas en Castrelos». Propuesta: subtítulo «Quedada · 22 dic» con enlace a la ficha; vacío «Aún no hay mensajes».

### M-4 · Chat y teclado · correcto
Con viewport reducido (teclado simulado) el campo de escribir y el último mensaje siguen a la vista. No se probó teclado real en iOS.
