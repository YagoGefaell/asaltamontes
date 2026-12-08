import { useEffect, useState } from 'react'
import FirstStepsCard from './FirstStepsCard.jsx'
import { useFirstSteps } from '../hooks/useFirstSteps.js'
import { useAuth } from '../../auth/hooks/useAuth'
import { useUpcomingNear } from '../../events/hooks/useUpcomingNear.js'
import { getRecommendedCommunitiesRequest } from '../../communities/services/communities.service.js'
import { zoneCommunity } from '../../communities/utils/zoneCommunity.js'

const RECOMMENDED = 5

/** Where the steps lead: the next event near her and the community of her zone. Read only when the card shows. */
function FirstStepsWithTargets({ steps }) {
  const upcoming = useUpcomingNear()
  const zoneCity = useAuth()?.currentUser?.homeZone?.city
  const [communities, setCommunities] = useState([])

  useEffect(() => {
    let active = true
    getRecommendedCommunitiesRequest({ limit: RECOMMENDED })
      .then((page) => active && setCommunities(page.items))
      .catch(() => {})
    return () => {
      active = false
    }
  }, [])

  // «Únete a tu comunidad»: the verified one of her zone if it is among the recommended, else the best recommended
  const community = zoneCommunity(communities, zoneCity)

  return (
    <FirstStepsCard
      steps={steps}
      community={community}
      event={upcoming.events[0]}
      onZoneSaved={() => {
        steps.markZone()
        upcoming.reload()
      }}
      onClose={steps.dismiss}
    />
  )
}

/** «Primeros pasos» on her own profile (T86a; Yago, 2026-12-08: on the profile, not on Home). */
export default function ProfileFirstSteps() {
  const steps = useFirstSteps()
  return steps.visible ? <FirstStepsWithTargets steps={steps} /> : null
}
