import i18n from './index.js'

/**
 * A lookup of labels that reads the dictionary each time (T131): `labels('events.levels', ['BEGINNER'])` gives an object
 * whose `BEGINNER` is `t('events.levels.BEGINNER')` in the language active when it is read, so the module-level maps
 * keep working with `MAP[key]` and `Object.entries(MAP)` and still follow a change of language without reloading.
 */
export function labels(prefix, keys) {
  const map = {}
  for (const key of keys) {
    Object.defineProperty(map, key, { enumerable: true, get: () => i18n.t(`${prefix}.${key}`) })
  }
  return Object.freeze(map)
}
