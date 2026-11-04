const MARGIN = 8; // px que se dejan libres hasta el borde de la pantalla
const GAP = 4; // px entre el ancla y el menú

/**
 * Cálculo puro de la posición: debajo del ancla (o encima si no cabe), alineado al borde derecho del ancla
 * si esta queda en la mitad derecha de la pantalla y al izquierdo si no, y siempre dentro de la pantalla.
 */
export function computeMenuPosition(anchor, menu, viewport) {
  const maxLeft = Math.max(MARGIN, viewport.width - menu.width - MARGIN);
  const preferred = (anchor.left + anchor.right) / 2 > viewport.width / 2 ? anchor.right - menu.width : anchor.left;
  const left = Math.min(Math.max(preferred, MARGIN), maxLeft);

  const below = anchor.bottom + GAP;
  const above = anchor.top - GAP - menu.height;
  const fitsBelow = below + menu.height <= viewport.height - MARGIN;
  let top = fitsBelow || above < MARGIN ? below : above;
  top = Math.min(Math.max(top, MARGIN), Math.max(MARGIN, viewport.height - menu.height - MARGIN));
  return { left, top };
}

