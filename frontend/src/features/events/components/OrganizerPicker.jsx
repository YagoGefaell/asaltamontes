import { useState } from 'react'
import { useAuth } from '../../auth/hooks/useAuth'
import Avatar from '../../../shared/ui/Avatar'
import BottomSheet from '../../../shared/ui/BottomSheet'
import CommunityName from '../../../shared/ui/VerifiedBadge'
import { organizerOptions, selectedKey, VISIBLE_OPTIONS } from '../utils/organizerOptions.js'

function Option({ option, checked, onSelect, me }) {
  return (
    <label className={`event-form__type${checked ? ' event-form__type--on' : ''}`}>
      <input type="radio" name="organizer" checked={checked} onChange={() => onSelect(option)} />
      {/* Who will appear as organizer: the community with its picture, or herself with hers */}
      <span className="organizer-picker__avatar" aria-hidden="true">
        {option.signed
          ? <Avatar src={option.community.imageUrl} name={option.community.name} size="sm" />
          : <Avatar src={me?.profilePictureUrl} name={me?.fullName || me?.username || 'Yo'} size="sm" />}
      </span>
      <span>
        <span className="event-form__type-name">
          {option.signed ? <CommunityName name={option.title} verified={option.community.verified} /> : option.title}
        </span>
        <span className="event-form__hint">{option.hint}</span>
      </span>
    </label>
  )
}

/** «¿Quién la organiza?»: one tap per option, no drop-downs nor switches (UX-7). */
export default function OrganizerPicker({ communities, values, onSelect }) {
  const [sheetOpen, setSheetOpen] = useState(false)
  const { currentUser } = useAuth()
  const options = organizerOptions(communities)
  const current = selectedKey(values)
  const visible = options.slice(0, VISIBLE_OPTIONS)
  // The chosen one is always in sight, also when it came from the sheet or from the link of a community
  const chosen = options.find((o) => o.key === current)
  if (chosen && !visible.includes(chosen)) visible.push(chosen)
  const hidden = options.length - visible.length

  const choose = (option) => {
    onSelect(option)
    setSheetOpen(false)
  }

  return (
    <>
      <div className="event-form__types" role="radiogroup" aria-label="¿Quién la organiza?">
        {visible.map((option) => <Option key={option.key} option={option} checked={option.key === current} onSelect={choose} me={currentUser} />)}
      </div>
      {hidden > 0 && (
        <button type="button" className="organizer-picker__more" onClick={() => setSheetOpen(true)}>
          Ver más ({hidden})
        </button>
      )}
      <BottomSheet open={sheetOpen} title="¿Quién la organiza?" onClose={() => setSheetOpen(false)} half>
        <div className="event-form__types" role="radiogroup" aria-label="Todas las opciones">
          {options.map((option) => <Option key={option.key} option={option} checked={option.key === current} onSelect={choose} me={currentUser} />)}
        </div>
      </BottomSheet>
    </>
  )
}
