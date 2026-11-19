// T53b: the Explore mosaic. Each post takes the shape of its first photo (tall 1×2, wide 2×1 or square 1×1) in a
// 3-column grid. Placement is greedy and in order: every post goes to the first free cell, so there are no holes, the
// same list always gives the same mosaic, and loading more never moves what is already on screen.

export const COLUMNS = 3;
const TALL = 1.2; // height / width at or above: vertical
const WIDE = 0.83; // at or below: horizontal

/** `tall`, `wide` or `square` from the first photo; without its size (older photos), `square`. */
export function shapeOf(post) {
  const photo = post?.media?.[0];
  const width = Number(photo?.width);
  const height = Number(photo?.height);
  if (!(width > 0) || !(height > 0)) return "square";
  const ratio = height / width;
  if (ratio >= TALL) return "tall";
  if (ratio <= WIDE) return "wide";
  return "square";
}

/**
 * `[{ post, shape, row, column, rows, columns }]`, with 0-based row and column. A wide post that does not fit in the
 * last column becomes square there: the order is kept and no hole is left behind.
 */
export function layoutMosaic(posts) {
  const taken = new Set();
  const key = (row, column) => `${row}:${column}`;
  const tiles = [];
  let cursor = 0; // index of the first cell that may be free, row by row
  for (const post of posts) {
    while (taken.has(key(Math.floor(cursor / COLUMNS), cursor % COLUMNS))) cursor += 1;
    const row = Math.floor(cursor / COLUMNS);
    const column = cursor % COLUMNS;
    let shape = shapeOf(post);
    if (shape === "wide" && (column === COLUMNS - 1 || taken.has(key(row, column + 1)))) shape = "square";
    const rows = shape === "tall" ? 2 : 1;
    const columns = shape === "wide" ? 2 : 1;
    for (let r = 0; r < rows; r += 1) {
      for (let c = 0; c < columns; c += 1) taken.add(key(row + r, column + c));
    }
    tiles.push({ post, shape, row, column, rows, columns });
  }
  return tiles;
}
