# Comunidades: lista, ficha, ajustes, muro

### C-1 · Lista de comunidades: solo las mías y gran vacío · Gusto · S · impacto bajo
**Problema.** `/communities` muestra únicamente mis comunidades (3 filas) y ~70 % de pantalla en blanco; descubrir otras exige la lupa. Para una usuaria nueva sería una pantalla vacía.
**Captura.** ![lista](img/comunidades-lista.png)
**Propuesta.** Debajo de las mías, un bloque «Cerca de ti» con filas (la búsqueda ya lo hace) o, si no tiene ninguna, el vacío con una frase y enlace a Buscar. Evitar convertirlo en una segunda pantalla de Buscar.

### C-2 · Ficha: contador «Quedadas 0» ambiguo · Gusto (verificar) · S · impacto medio
En Trail Vigo el contador marca «0» y debajo se listan dos «Últimas quedadas» (pasadas): probablemente cuenta solo las próximas, pero la etiqueta no lo dice. En comunidad ajena sin quedadas se muestra «0» y nada más. Propuesta: «Próximas» en la etiqueta o contar las totales. Confianza media: no se confirmó en el código qué cuenta.

### C-3 · Ficha de comunidad ajena casi vacía · Gusto · S · impacto bajo
**Captura.** ![ficha ajena](img/comunidad-ficha-ajena.png)
Sin quedadas ni publicaciones, lo único accionable es «Unirse» y el avatar con inicial gigante. Propuesta: en el hueco de «Próximas quedadas» poner «Aún no hay quedadas» sin más; si es capitana, un enlace «Crear quedada».

### C-4 · Engranaje sin texto y sin enlace a «Crear quedada» para capitanas · Gusto · S · impacto medio
La capitana ve un engranaje (ajustes) y ninguna acción de «Crear quedada de la comunidad» en su ficha, aunque es lo que más hará. Propuesta: botón secundario «Crear quedada» bajo la descripción, solo para capitanas.

### C-5 · Ajustes de comunidad: correcto · —
**Captura.** ![ajustes](img/comunidad-ajustes.png) Lista agrupada, chevrons solo donde abre pantalla, «Borrar comunidad» en rojo sin caja. No cambiar.

### Bug asociado
**BUG-203**: al cambiar de comunidad sin desmontar la pantalla se vuelve a la anterior.
