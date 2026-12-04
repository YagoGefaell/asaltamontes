# BUG-157 — Nombres de comunidad iguales a la vista con caracteres invisibles

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-04, `security-reviewer` de T75

## Dónde
`community/service/SlugGenerator.normalizeName` (usa `\s`)

## Qué pasa
En Java, `\s` no incluye el espacio duro (NBSP, U+00A0) ni los caracteres de anchura cero (U+200B, U+200D, U+FEFF). Una comunidad puede llamarse «Asaltamontes Vigo» con un NBSP o un carácter invisible y pasar la comprobación de unicidad, aunque a la vista sea igual que la oficial. Sirve para suplantar.

## Arreglo propuesto
En `normalizeName`, quitar los caracteres de formato (`\p{Cf}`) y tratar como espacio cualquier `\p{Z}` (o normalizar a NFKC) antes de colapsar espacios. Test: crear «Asaltamontes Vigo» y luego la misma con NBSP o U+200B → 409.
