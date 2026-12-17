# Panel de administración

**No auditado visualmente.** El seed no incluye personal (staff) y no se crearon cuentas en la BD de pruebas para no alterar datos más allá de la demo; con `demo` `/admin` redirige a `/`, correcto. Solo se leyó la estructura de rutas (`/admin/status|metrics|users|reports|feedback|verifications|invites|zones`).

Sugerencia para una ronda futura: añadir un usuario `staff` al seed (solo perfil `seed`) y repetir la auditoría; es un panel de uso interno y de gusto poco relevante frente al resto.
