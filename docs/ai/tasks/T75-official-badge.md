# T75 — Renombrar desde el panel sin perder el sello, y aviso de capitana

- **Estado:** hecho
- **Fase:** 0 (reajuste) · **Área:** comunidades, quedadas · **Prioridad:** media · **Tipo:** reajuste
- **Decisión:** D-077 (sustituye a D-060 salvo sus puntos 5 y 6)
- **Rama:** `feat/T75-official-badge`
- **Tamaño:** S (una PR)

## Objetivo
Lo que queda de D-060 tras D-077: que la administración pueda renombrar una comunidad verificada sin quitarle el sello (fusión de Vigo), y que las miembros se enteren de las quedadas de cualquier capitana.

## Alcance
- `PATCH /api/admin/communities/{slug}/name` (solo ADMIN): renombra sin llamar a `revokeIfVerified` y lo apunta en `admin_audit_log` (`COMMUNITY_RENAMED`, «antes → después»). El renombrado de la propietaria y el cambio de propietaria siguen quitando el sello.
- Panel › Verificaciones: tarjeta «Renombrar una comunidad».
- V-3: el aviso salta cuando publica **cualquier capitana**, firmada o no. El payload lleva `hosted`: el texto habla como la comunidad («"Trail Vigo" ha publicado…») o como ella («Lucía ha publicado… en "Trail Vigo"»).

## Fuera de alcance (descartado por D-077)
El rótulo «Oficial Asaltamontes», restringir la firma a comunidades verificadas y la migración que desfirmaba.

## Criterios de aceptación
- [x] Renombrar desde el panel conserva el sello; desde la comunidad, lo quita.
- [x] Publicar como capitana avisa a las miembros, firmada o no, con el texto que corresponde.
