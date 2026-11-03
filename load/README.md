# load/ — escenarios k6 (T28)

Scripts de k6 para medir el servidor público desde el portátil. **Procedimiento completo, decisiones y vaciado posterior: [`docs/ai/load-testing.md`](../docs/ai/load-testing.md).** Se lanzan siempre desde la raíz del repo.

| Fichero | Para qué |
|---|---|
| `smoke.js` | Humo de 30 s: 1 login, lecturas, 1 mensaje de chat, 1 inscripción |
| `prepare-tokens.js` | Login lento (4/min) de las 100 cuentas del pool → `data/tokens.json` (una vez, ≈25 min) |
| `navigation.js` | Login → home → eventos → detalle → comunidades |
| `chat.js` | Conexiones STOMP concurrentes enviando mensajes; mide la entrega |
| `event-burst.js` | Ráfaga de inscripciones a un evento popular |
| `lib/` | Configuración (`BASE_URL`, umbrales), sesiones, helpers HTTP, STOMP mínimo, métricas |

```bash
export LT_PASSWORD='...'                                   # la misma con la que se sembró (scripts/seed/seed.sh)
k6 run load/smoke.js
k6 run load/prepare-tokens.js
k6 run --summary-export=load/results/navigation.json load/navigation.js
```

`data/` y `results/` no se versionan (tokens = credenciales).
