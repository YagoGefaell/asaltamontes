/**
 * «Her community» among the recommended ones (T86a, T86b): the verified one of her zone if it is there, else the best
 * recommended; `undefined` with none.
 */
export function zoneCommunity(recommended, zoneCity) {
  const city = zoneCity?.toLowerCase();
  return recommended.find((c) => c.verified && city && c.city?.toLowerCase() === city) ?? recommended[0];
}
