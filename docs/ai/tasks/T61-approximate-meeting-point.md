# T61 — El punto exacto y quién lo ve

- **Estado:** hecho (reescrita el 2026-12-01 por D-056; la versión anterior, «zona aproximada hasta apuntarse», queda descartada)
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** nada
- **Rama sugerida:** `feat/T61-who-sees-the-point`
- **Tamaño:** S
- **Brief:** §4 (punto exacto), A-3, S-2, matizados por D-056

## Objetivo
Que la organizadora sepa, antes de publicar, quién va a ver el punto exacto de su quedada y cómo limitarlo. Ocultar el punto no protege (D-056): la protección está en quién puede ver la quedada.

## Contexto
- `EventForm.jsx`: con comunidad, «Quién puede verla» ofrece «Todas» o «Solo miembros de la comunidad» (`visibility`). Sin comunidad, la quedada es siempre pública.
- `EventRepository.canView` y `EventService.canView` ya aplican la visibilidad en todas las salidas.

## Alcance
- **Formulario** (crear y editar, y después el paso «Dónde» de T64):
  - Pública: una línea bajo «Quién puede verla» o bajo el punto: «Cualquiera con cuenta verá la quedada y el punto exacto».
  - Sin comunidad: «Es pública: cualquiera con cuenta la verá, con el punto exacto. Para que solo la vean las de tu comunidad, organízala en ella».
  - «Solo miembros de la comunidad»: «Solo las miembros de {comunidad} verán la quedada y el punto».
  - Texto corto, gris, 14 px (DESIGN §2 bis). Nada de pop-ups.
- **Ficha:** sin cambios en el punto (se ve exacto a quien puede verla). Si es «Solo miembros», una etiqueta discreta «Solo miembros de {comunidad}».
- **Sin sesión** (T60): nunca el punto exacto ni su nombre, solo la ciudad. Lo implementa T60a en su DTO público; aquí solo se deja documentado.

## Fuera de alcance
Zona aproximada y desplazamiento del centro (descartados, D-056). «Con aprobación» (Q2, D-056.4). Visibilidad «solo mis seguidoras» para quedadas personales: la pide Yago en la PR 409, va en T72 (D-057). Elegir quién organiza: T73.

## Criterios de aceptación
- [x] Antes de publicar, el formulario dice quién verá la quedada y el punto, según la visibilidad elegida.
- [x] Una quedada «Solo miembros» lo indica en la ficha.

## Tests requeridos
- Componente: el texto cambia con la visibilidad y con o sin comunidad. `/ui-review` del formulario y de la ficha.

## Cómo quedó
- `whoSeesThePoint` (`utils/eventForm.js`) da la línea según la comunidad y la visibilidad. Va bajo el punto de encuentro, en crear y editar, siempre visible. Sin comunidades, o al editar, no sugiere «organízala en ella», porque no se puede.
- La ficha lleva la etiqueta «Solo miembros de {comunidad}» junto a la fecha, con el mismo estilo que «Eres la organizadora».
