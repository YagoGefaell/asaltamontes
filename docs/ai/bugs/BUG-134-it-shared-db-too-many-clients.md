# BUG-134 — La suite de IT agota las conexiones de la BD compartida («too many clients already»)

- **Estado:** OK de Yago (2026-11-18): pool pequeño **solo en el perfil de test** (`maximum-pool-size=3`, `minimum-idle=0`); no se toca la configuración de producción. Se hace primero porque estabiliza el CI de lo demás.
- **Severidad:** media (hace fallar el CI de forma intermitente según el número de contextos; la app no está afectada)
- **Confianza:** confirmado
- **Área:** backend (tests)
- **Tarea que lo resuelve:** ninguna (PR `test/` propia)
- **Detectado:** 2026-11-17, `./mvnw verify` de T42a

## Dónde
`backend/src/test/java/.../support/AbstractIntegrationTest.java` (un único PostgreSQL de Testcontainers para toda la JVM) y los ITs con `@TestPropertySource`/propiedades propias (unos 19 archivos), cada uno con su propio contexto Spring.

## Qué pasa
Cada combinación distinta de propiedades crea un contexto Spring nuevo que Spring cachea, y cada contexto abre su propio pool Hikari (10 conexiones por defecto, `DB_POOL_SIZE`). Todos comparten el PostgreSQL de Testcontainers (100 conexiones por defecto). Al añadir un IT con propiedades nuevas se superó el límite y `MediaUploadLimitIT` falló con `FATAL: sorry, too many clients already` al cargar su contexto. Quitar el contexto extra lo arregló: cualquier IT nuevo con propiedades propias puede volver a tumbarlo.

## Cómo reproducir
`./mvnw -B verify` completo con un IT más con `@TestPropertySource` distinto.

## Arreglo propuesto
En el perfil `test`: `spring.datasource.hikari.maximum-pool-size=3` y `minimum-idle=0` (o subir `max_connections` del contenedor con `withCommand("-c", "max_connections=300")`). Mientras tanto, preferir tests unitarios para lo que solo necesita propiedades distintas (p. ej. `PushDeviceControllerTest`).
