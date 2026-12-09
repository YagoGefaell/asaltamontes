import { describe, expect, it } from "vitest";
import { zoneCommunity } from "./zoneCommunity";

const vigo = { slug: "asaltamontes-vigo", city: "Vigo", verified: true };
const other = { slug: "trail-vigo", city: "Vigo", verified: false };
const madrid = { slug: "asaltamontes-madrid", city: "Madrid", verified: true };

describe("zoneCommunity", () => {
  it("prefers the verified community of her zone, whatever the case of the city", () => {
    expect(zoneCommunity([other, madrid, vigo], "vigo")).toBe(vigo);
  });

  it("falls back to the best recommended, and to nothing with none", () => {
    expect(zoneCommunity([other, madrid], "Vigo")).toBe(other);
    expect(zoneCommunity([madrid, vigo], undefined)).toBe(madrid);
    expect(zoneCommunity([], "Vigo")).toBeUndefined();
  });
});
