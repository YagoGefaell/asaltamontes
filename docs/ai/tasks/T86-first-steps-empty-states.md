# T86 — Primeros pasos y estados vacíos que enseñan a usar la app

- **Estado:** hecho (T86a y T86b)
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

## División en sub-PRs (2026-12-07)
- **T86a** (`feat/T86a-first-steps`) — tarjeta «Primeros pasos» **en su perfil** (Yago, 2026-12-08, PR 433: no en Inicio) y su sitio en `DESIGN.md`.
  - Backend: `GET /api/users/me/first-steps` (`visible`, `zone`, `community`, `event`) y `DELETE` para cerrarla; columna `user_profiles.first_steps_dismissed_at` (V57). Los pasos se calculan de lo que ha hecho: zona guardada; miembro de alguna comunidad (silenciada cuenta, expulsada o fusionada no); apuntada o en lista de espera de alguna quedada (las que organiza, también). `visible` = no la ha cerrado, no ha hecho los 3 y es nueva (sin ninguna quedada, o cuenta de < 30 días).
  - Frontend: `FirstStepsCard` en su perfil, bajo «Editar perfil» (`ProfileFirstSteps`, que solo pide comunidades y quedadas si la tarjeta sale). «Usar mi ubicación» sale a un hook común con la franja (`useLocateZone`). La comunidad es la verificada de su zona si está entre las recomendadas, si no la mejor recomendada (sin ninguna, `/communities`); la quedada, la primera de «Próximas cerca de ti» (sin ninguna, `/events`).
- **T86b** (`feat/T86b-empty-states`) — repaso de los estados vacíos (Quedadas, comunidad sin quedadas, Mis quedadas, Comunidades, perfil, mensajes), con lo que absorbe de T70b. Incluye el vacío del feed de Inicio («Aún no hay publicaciones», que hoy lleva icono y una explicación).
  - Hecho: `shared/ui/EmptyNote` (una línea gris de 14 px y un enlace, sin icono). Inicio se queda sin estado vacío (D-053.2): con el feed vacío salen solo las filas de sugerencias. Quedadas: «Aún no hay quedadas este mes. Crea la primera» y, por día, «No hay quedadas este día. Crea una» (sin enlace en días pasados); sin «en Vigo» porque el calendario enseña todas las quedadas, no las de su zona. Comunidad: «Aún no hay quedadas. Sé la primera en organizar una» (cualquier miembro), «Aún no hay publicaciones. Publica la primera» (capitanas). Comunidades: «Aún no estás en ninguna comunidad. Únete a <la de su zona>» (la misma elección que «Primeros pasos»; sin recomendada, «Busca la tuya»). Perfil propio: «Busca una» (quedadas), «Únete a una» (comunidades), «Publica algo»; en el de otra, solo el texto. Mensajes: «Aún no tienes conversaciones. Crea un grupo».

## Criterios de aceptación
- [ ] Una cuenta nueva ve la tarjeta; al completar o cerrar, no vuelve en ningún dispositivo.
- [ ] Cada estado vacío dice qué hacer y enlaza la acción.
- [ ] Sin ilustraciones ni ventanas emergentes (D-053).

## Tests requeridos
- Componentes de la tarjeta (pasos, cerrar) y de cada estado vacío. `/ui-review` de cada pantalla tocada.
