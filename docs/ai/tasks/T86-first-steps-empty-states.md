# T86 — Primeros pasos y estados vacíos que enseñan a usar la app

- **Estado:** pendiente
- **Fase:** A (adelantada de la B: las usuarias no saben usar la app) · **Área:** onboarding · **Prioridad:** alta · **Tipo:** mejora
- **Propuesta:** P3 (onboarding mínimo) · **Decisión:** D-069 (matiza D-053.2)
- **Depende de:** T59b (Inicio)
- **Rama sugerida:** `feat/T86-first-steps`
- **Tamaño:** M (solo frontend salvo el estado de los pasos)

## Alcance
- Tarjeta **«Primeros pasos»** en Inicio, solo para usuarias nuevas (sin ninguna quedada apuntada, o cuenta de < 30 días), que se puede cerrar: (1) Pon tu zona → «Usar mi ubicación»; (2) Únete a tu comunidad → la oficial de su zona; (3) Apúntate a una quedada → la próxima recomendada. Cada paso se marca solo; la tarjeta desaparece al completarlos o al cerrarla (recordado en el servidor, para que valga en todos sus dispositivos).
- Repaso de **todos** los estados vacíos con una acción concreta (DESIGN §estados vacíos, solo texto): Quedadas («Aún no hay quedadas esta semana en Vigo. Crea la primera»), comunidad sin quedadas («Sé la primera en organizar una»), Mis quedadas, Comunidades («Únete a Asaltamontes Vigo»), perfil, mensajes.
- Actualizar `DESIGN.md` con la excepción de Inicio (D-069).
- **Absorbe T70b** (D-074.4): estados vacíos de texto corto, sin ilustraciones, donde hacen falta.

## Criterios de aceptación
- [ ] Una cuenta nueva ve la tarjeta; al completar o cerrar, no vuelve en ningún dispositivo.
- [ ] Cada estado vacío dice qué hacer y enlaza la acción.
- [ ] Sin ilustraciones ni ventanas emergentes (D-053).

## Tests requeridos
- Componentes de la tarjeta (pasos, cerrar) y de cada estado vacío. `/ui-review` de cada pantalla tocada.
