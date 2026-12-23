import i18n from '../../../i18n/index.js'

const isCaptain = (community) => community.role === 'OWNER' || community.role === 'MODERATOR'

/**
 * The ways she can organize (T73, D-057.2): on her own; in the name of each community where she is a captain (D-054);
 * and herself inside each of her communities. Each option carries what it sets in the form and its line in the
 * «Organiza» drop-down (T103).
 */
export function organizerOptions(communities) {
  const options = [{ key: 'self', communityId: '', hostedByCommunity: false, title: i18n.t('eventForm.organizer.self') }]
  // Signing as the community first: for a captain it is the usual choice
  for (const c of communities.filter(isCaptain)) {
    options.push({ key: `as-${c.id}`, communityId: String(c.id), hostedByCommunity: true, title: c.name })
  }
  for (const c of communities) {
    options.push({ key: `in-${c.id}`, communityId: String(c.id), hostedByCommunity: false, title: i18n.t('eventForm.organizer.selfIn', { community: c.name }) })
  }
  return options
}

export function selectedKey(values) {
  if (!values.communityId) return 'self'
  return `${values.hostedByCommunity ? 'as' : 'in'}-${values.communityId}`
}
