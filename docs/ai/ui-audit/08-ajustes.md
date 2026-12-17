# Ajustes

**Captura.** ![ajustes](img/ajustes.png)

### S-1 · Cuatro filas legales al mismo nivel que la cuenta · Gusto · S · impacto bajo
Términos, Privacidad, Cookies y Normas ocupan un tercio de la lista. Está bien que vivan aquí (Yago: enlaces explicativos en Ajustes). Propuesta: una sola fila «Legal y normas» con pantalla de lista; Ajustes queda en Cuenta / Aplicación.

### S-2 · «Verificar email» como fila fija · Gusto · S · impacto bajo
Si el email no está verificado es una acción pendiente; mejor un aviso al principio que una fila más.

### S-3 · Visita a Ajustes lanza una petición a `/api/admin/reports?limit=1` que da 403 a las no-staff · Gusto (técnico) · S
`useIsStaff` descubre el rol sondeando un endpoint de moderación. Genera un 403 por visita en consola para el 99 % de las usuarias. Propuesta: exponer el rol en `/api/users/me` y quitar el sondeo. No se registra como bug: es una decisión de diseño que funciona.

### S-4 · Resto correcto
Lista agrupada, chevron solo en las que abren pantalla, «Cerrar sesión» en rojo sin caja.
