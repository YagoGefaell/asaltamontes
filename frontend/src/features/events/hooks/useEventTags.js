import { useEffect, useState } from 'react'
import { getEventTagsRequest } from '../services/eventTags.service.js'

/**
 * T84: the active tags, [{slug, name}] in the order of the chips. Empty while loading and if it fails: the tags are
 * optional, so a failure only hides their chips.
 */
export function useEventTags() {
  const [tags, setTags] = useState([])
  useEffect(() => {
    let active = true
    getEventTagsRequest()
      .then((list) => { if (active) setTags(list) })
      .catch(() => {})
    return () => { active = false }
  }, [])
  return tags
}
