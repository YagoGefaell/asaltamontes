# BUG-234 — La CI del backend falla a veces al descargar Maven

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** infra
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia). Toca `.github/workflows/`: el token de los agentes no tiene el scope `workflow`, así que lo hace Yago o un token con ese permiso
- **Detectado:** 2026-12-22, dos veces en un día (#569 y #582)

## Dónde
`.github/workflows/ci.yml:15-23` (job `validate-backend`: `setup-java` con `cache: maven` y después `./mvnw -B clean verify`) y `backend/.mvn/wrapper/maven-wrapper.properties` (`distributionType=only-script`, `distributionUrl` a `repo.maven.apache.org`).

## Qué pasa
`cache: maven` de `actions/setup-java` solo guarda `~/.m2/repository`, no `~/.m2/wrapper`. En cada ejecución, el wrapper descarga la distribución de Maven 3.9.11 desde Maven Central con `wget`, sin reintentos. Cuando esa descarga falla, el job se para en unos 10 segundos con `wget: Failed to fetch …apache-maven-3.9.11-bin.zip`, sin compilar ni pasar tests, y la PR sale en rojo sin motivo. Hay que relanzar el job a mano. Hoy, 2026-12-22, ha pasado en las ejecuciones 51006922696 (#569) y 51052354954 (#582); el relanzamiento pasó.

## Cómo reproducir
No es determinista: depende de la red del runner y de Maven Central. Se ve en el log del paso «Build and test Backend».

## Arreglo propuesto
Antes del paso de Maven en `ci.yml`, guardar en caché la distribución del wrapper:
```yaml
      - name: Cache Maven wrapper
        uses: actions/cache@v4
        with:
          path: ~/.m2/wrapper
          key: maven-wrapper-${{ hashFiles('backend/.mvn/wrapper/maven-wrapper.properties') }}
```
Con la caché llena, la descarga ya no ocurre. Para la primera ejecución tras cambiar de versión, se puede añadir un reintento sencillo (`./mvnw -v || (sleep 15 && ./mvnw -v)`) antes de `verify`. Ninguna otra workflow llama a `mvnw`; las imágenes Docker usan su propio Maven.
