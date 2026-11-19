// Limits of a suspension, the same as the backend's SuspendUserDto (1 to 3650 days, or permanent).
export const MAX_SUSPENSION_DAYS = 3650

/** True for a whole number of days the backend accepts. */
export function validSuspensionDays(days) {
  const number = Number(days)
  return Number.isInteger(number) && number >= 1 && number <= MAX_SUSPENSION_DAYS
}
