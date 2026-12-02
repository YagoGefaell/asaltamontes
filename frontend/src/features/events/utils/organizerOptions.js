/** How many options show before «Ver más» opens the rest in a sheet. */
export const VISIBLE_OPTIONS = 4

const isCaptain = (community) => community.role === 'OWNER' || community.role === 'MODERATOR'

/**
 * The ways she can organize (T73, D-057.2): on her own; herself inside each of her communities; and, where she is a
 * captain, in the name of the community (D-054). Each option carries what it sets in the form.
 */
export function organizerOptions(communities) {
  const options = [{ key: 'self', communityId: '', hostedByCommunity: false, title: 'Yo, por mi cuenta', hint: 'Se verá como quedada tuya' }]
  // Signing as the community first: for a captain it is the usual choice, and it must not hide behind «Ver más»
  for (const c of communities.filter(isCaptain)) {
    options.push({ key: `as-${c.id}`, communityId: String(c.id), hostedByCommunity: true, title: c.name, community: c, signed: true,
      hint: `En nombre de la comunidad: «Quedada de ${c.name}»` })
  }
  for (const c of communities) {
    options.push({ key: `in-${c.id}`, communityId: String(c.id), hostedByCommunity: false, title: `Yo, en ${c.name}`, community: c,
      hint: 'Tuya, dentro de la comunidad' })
  }
  return options
}

export function selectedKey(values) {
  if (!values.communityId) return 'self'
  return `${values.hostedByCommunity ? 'as' : 'in'}-${values.communityId}`
}
