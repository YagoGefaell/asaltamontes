# Informe de prueba de carga — AAAA-MM-DD

> Plantilla (T28). Copia este fichero a `load-test-<AAAA-MM-DD>.md` y rellénalo **solo con lo medido**. Lo que no se haya medido se deja como «no medido». Procedimiento: [`../load-testing.md`](../load-testing.md).

## 1. Entorno
| | |
|---|---|
| Servidor | _p. ej. Hetzner CAX21 (4 vCPU / 8 GB), `https://app.asaltamontesfemale.com`_ |
| Versión desplegada | _commit / versión (`/actuator/info` o último deploy)_ |
| Configuración relevante | _`DB_POOL_SIZE`, `BACKEND_JAVA_OPTS`, `mem_limit` del backend, `REGISTRATION_MODE`…_ |
| Cliente | _portátil, CPU/RAM, conexión (Ethernet/Wi-Fi), versión de k6_ |
| Latencia portátil → servidor | _`ping` medio (ms)_ |
| Seed | _parámetros `LT_*` usados y la fila de totales que imprimió_ |
| Hora de inicio / fin | |

## 2. Objetivos (D-017)
| Objetivo | Resultado | ¿Cumple? |
|---|---|---|
| 100 usuarias virtuales concurrentes | | |
| REST p95 < 500 ms | | |
| Entrega de mensajes p95 < 1 s | | |
| 0 errores 5xx (`server_errors`) | | |
| Login p95 < 1 s | | |

## 3. Resultados por escenario
Una tabla por ejecución (copia las cifras del resumen de k6; guarda el `--summary-export` fuera del repo).

### 3.1 Navegación (`load/navigation.js`)
| VUs | Peticiones | p50 | p95 | p99 | máx | 5xx | 429 | checks |
|---|---|---|---|---|---|---|---|---|
| | | | | | | | | |

Por endpoint (los más lentos): _endpoint · p95 · comentario_

### 3.2 Chat (`load/chat.js`)
| VUs | Mensajes enviados | Entregas recibidas | `chat_delivery_ms` p50 / p95 / máx | `stomp_errors` | Desconexiones |
|---|---|---|---|---|---|
| | | | | | |

### 3.3 Ráfaga de inscripciones (`load/event-burst.js`)
| VUs | Uniones OK (GOING / WAITLIST) | join p95 | leave p95 | 5xx | ¿`attendeeCount ≤ capacity` siempre? |
|---|---|---|---|---|---|
| | | | | | |

## 4. Punto de saturación
| VUs | p95 REST | p95 chat | 5xx | CPU backend / BD | Pool BD (pending) | Heap | Observaciones |
|---|---|---|---|---|---|---|---|
| 50 | | | | | | | |
| 100 | | | | | | | |
| 150 | | | | | | | |
| 200 | | | | | | | |

**Satura en:** _N usuarias virtuales; el primer síntoma fue …_

## 5. Métricas del servidor
_Adjunta las series relevantes del muestreo de Prometheus (sección 3.7 de `load-testing.md`): `hikaricp_connections_pending`, `process_cpu_usage`, `jvm_memory_used_bytes`, `asaltamontes_websocket_sessions_active`, `executor_active_threads`…_

## 6. Cuellos de botella y recomendaciones
| # | Cuello de botella | Evidencia | Propuesta (variable, índice, código…) | Tarea / bug |
|---|---|---|---|---|
| 1 | | | | |

## 7. Limitaciones de esta medición
_Latencia del cliente, otros procesos en el servidor, datos sintéticos (reducidos), un solo cliente…_

## 8. Vaciado
- [ ] Opción A (solo seed) / B (BD vacía) ejecutada · fecha:
- [ ] Imágenes revisadas
- [ ] Backups posteriores al seed borrados (y copia externa, si estaba activa)
- [ ] `stats` a cero · `https://<dominio>/actuator/health` OK
- [ ] `load/data/tokens.json` borrado del portátil
