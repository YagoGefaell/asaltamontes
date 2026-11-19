import { describe, expect, it } from "vitest";
import { COLUMNS, layoutMosaic, shapeOf } from "./exploreMosaic.js";

const post = (id, width, height) => ({ id, media: [{ thumb: `t${id}`, medium: `m${id}`, width, height }] });
const SHAPES = { t: [600, 1200], w: [1200, 600], s: [800, 800] };
const fromPattern = (pattern) => pattern.split("").map((letter, i) => post(`p${i}`, ...SHAPES[letter]));

/** Every cell covered once, and only the cells after the last placed post may be empty. */
function checkNoHoles(tiles) {
  const cells = new Map();
  for (const tile of tiles) {
    for (let r = 0; r < tile.rows; r += 1) {
      for (let c = 0; c < tile.columns; c += 1) {
        const k = `${tile.row + r}:${tile.column + c}`;
        expect(cells.has(k)).toBe(false);
        cells.set(k, tile.post.id);
      }
    }
  }
  const lastStart = Math.max(...tiles.map((t) => t.row * COLUMNS + t.column));
  for (let index = 0; index < lastStart; index += 1) {
    expect(cells.has(`${Math.floor(index / COLUMNS)}:${index % COLUMNS}`)).toBe(true);
  }
}

describe("shapeOf (T53b)", () => {
  it("classifies by the proportion of the first photo", () => {
    expect(shapeOf(post("a", 600, 900))).toBe("tall"); // 1.5
    expect(shapeOf(post("a", 1000, 1200))).toBe("tall"); // exactly 1.2
    expect(shapeOf(post("a", 1200, 1000))).toBe("square"); // 0.833…
    expect(shapeOf(post("a", 1200, 996))).toBe("wide"); // 0.83
    expect(shapeOf(post("a", 1000, 1000))).toBe("square");
  });

  it("without a size (older photos) or without photos, square", () => {
    expect(shapeOf({ media: [{ thumb: "x" }] })).toBe("square");
    expect(shapeOf({ media: [{ width: 0, height: 10 }] })).toBe("square");
    expect(shapeOf({ media: [] })).toBe("square");
    expect(shapeOf({})).toBe("square");
  });
});

describe("layoutMosaic (T53b)", () => {
  it.each(["sss", "tss", "wss", "swt", "ssw", "ttt", "wwww", "twswtsswtwtw", "tttwwwsss", "stwstwstwwwt"])(
    "leaves no holes with %s", (pattern) => {
      checkNoHoles(layoutMosaic(fromPattern(pattern)));
    },
  );

  it("keeps the order: each post starts at or after the one before", () => {
    const tiles = layoutMosaic(fromPattern("twswtsswtwtwss"));
    for (let i = 1; i < tiles.length; i += 1) {
      const before = tiles[i - 1].row * COLUMNS + tiles[i - 1].column;
      expect(tiles[i].row * COLUMNS + tiles[i].column).toBeGreaterThan(before);
    }
  });

  it("a wide post that does not fit in the last column becomes square there", () => {
    const tiles = layoutMosaic(fromPattern("ssw"));
    expect(tiles[2]).toMatchObject({ shape: "square", row: 0, column: 2, columns: 1 });
    expect(layoutMosaic(fromPattern("ws"))[0]).toMatchObject({ shape: "wide", columns: 2 });
  });

  it("is deterministic: the same list gives the same mosaic", () => {
    const list = fromPattern("twswtsswtwtw");
    expect(layoutMosaic(list)).toEqual(layoutMosaic(list));
  });

  it("loading more never moves what is already placed", () => {
    const first = fromPattern("twswtss");
    const more = [...first, ...fromPattern("wtwtsws").map((p, i) => ({ ...p, id: `more${i}` }))];
    const before = layoutMosaic(first);
    const after = layoutMosaic(more);
    expect(after.slice(0, before.length)).toEqual(before);
  });
});
