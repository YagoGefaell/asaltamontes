# Quedadas: lista, mapa, ficha, crear

### Q-1 · El calendario ocupa el 55 % de la lista · Gusto · M · impacto medio
**Problema.** `/events` abre con el calendario mensual completo (~470 px) y la primera quedada queda al final de la pantalla. DESIGN §1: controles ≤ ~20 % y primer resultado a la vista. Con más quedadas la lista queda bajo el pliegue siempre.
**Captura.** ![lista](img/quedadas-lista.png)
**Propuesta.** Lista primero (próximas, agrupadas por día) y el calendario como vista alternativa o como tira semanal de una fila. Ya hay interruptor lista/calendario/mapa en la cabecera: usar la lista por defecto.

### Q-2 · Tres iconos de vista + lupa en la cabecera sin etiqueta · Gusto · S · impacto bajo
Calendario, mapa y lupa son iconos sueltos; el activo se distingue solo por el turquesa y la lupa lleva a Buscar (que ya está en la barra inferior de otras pantallas, pero aquí no). Propuesta: un control segmentado «Lista · Mapa» y quitar la lupa de esta pantalla (se busca en Buscar, como dice DESIGN).

### Q-3 · Mapa: encuadre inicial a toda Iberia · Gusto · S · impacto medio
Con dos quedadas en Vigo el mapa abre mostrando media Europa y un pin diminuto en la esquina. Propuesta: ajustar a los marcadores (o a la zona de la usuaria) y mostrar la lista de las quedadas visibles bajo el mapa en vez de solo «2 quedadas en esta zona».
**Captura.** ![mapa](img/quedadas-mapa.png)

### Q-4 · Crear quedada, paso 1: demasiadas decisiones y sin foto primero · Gusto · M · impacto alto
**Problema.** El paso 1 muestra título, «¿Quién la organiza?» con 4 radios grandes (yo, comunidad, yo en comunidad A, yo en comunidad B), «Ver más», «La ven: todas · Cambiar» y «Tipo» (más radios); el botón «Siguiente» está a un scroll de distancia. Para una usuaria sin comunidades se reduce, pero la capitana típica ve este bloque cada vez. Yago prefiere creación guiada: foto primero, nombre/descripción, ubicación después.
**Captura.** ![paso 1](img/crear-quedada-1.png)
**Propuesta.** Paso 1 = foto opcional + título (+ tipo como chips de 2-3 opciones con valor por defecto). Organizador: si solo tiene una opción, no mostrarla; si tiene varias, un único `Input as="select"` («Organiza: Yo / Trail Vigo»), no 4 radios. Visibilidad y «Ver más» pasan a un paso posterior o a «Más opciones» al final. Sin cambiar la estructura de 3 pasos ni el «Siguiente» fijo.

### Q-5 · Crear quedada, paso 3: tres obligatorios y varios opcionales a la vez · Gusto · M · impacto medio
**Problema.** Distancia, nivel, terreno (obligatorios) + ritmo, plazas y «Nadie se queda atrás» en una pantalla; el pie fijo avisa «Falta: distancia, nivel, terreno» solo al intentar publicar. Para un encuentro social («rodaje suave por la ría») pedir terreno y nivel es fricción.
**Captura.** ![paso 3](img/crear-quedada-3.png)
**Propuesta.** Valores por defecto razonables (Todos los niveles, Mixto) y obligar solo a distancia o nada; el ritmo opcional ya está bien. Quitar el aviso «Falta» hasta que falte algo tras tocar «Publicar» (ya es así) y marcar en rojo los campos.

### Q-6 · Ficha: «Entreno de comunidad» en una quedada sin comunidad · Gusto/dato · S · impacto medio
**Problema.** Debajo de la fecha pone «Entreno de comunidad» y debajo «Quedada de Demo Asaltamontes» (una persona). Contradice: el tipo se etiqueta como si fuera de comunidad aunque no lo sea. Puede ser solo dato de demo, pero la etiqueta del tipo `TRAINING` es ambigua.
**Captura.** ![ficha](img/quedada-ficha.png)
**Propuesta.** Etiquetar «Entreno» a secas, o no repetir el tipo si ya hay chip.

### Q-7 · Ficha: la información se repite y el mapa empuja «Quién va» fuera de pantalla · Gusto · M · impacto medio
**Problema.** Cuatro cajas (distancia, nivel, terreno, ritmo) + tarjeta amarilla «Nadie se queda atrás» + mapa de 220 px antes de ver quién va; en la lista esos mismos datos van como chips. Cuando se abre la ficha desde la tarjeta la usuaria ya vio distancia/nivel. La barra inferior fija («Puede que sí» / «Voy») tapa «Ver todas» al llegar al final.
**Propuesta.** Una sola fila de chips con los datos (como en la tarjeta) y «Nadie se queda atrás» como chip con texto breve; «Quién va» antes que el mapa; margen inferior para que la barra fija no tape el último bloque.

### Q-8 · Ficha de organizadora sin acción principal · Gusto · S · impacto bajo
Organizando, la barra muestra cuatro acciones iguales (Chat, Calendario, Compartir, Cómo llegar). Para quien organiza «Compartir» (llevar gente) es la acción natural. Propuesta: destacarla (rellena) y dejar las otras como secundarias.
