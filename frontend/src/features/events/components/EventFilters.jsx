import { useState } from 'react'
import BottomSheet from '../../../shared/ui/BottomSheet.jsx'
import Input from '../../../shared/forms/Input.jsx'
import Button from '../../../shared/forms/Button.jsx'
import ToggleSwitch from '../../../shared/ui/ToggleSwitch.jsx'
import { DATE_PRESETS, EMPTY_FILTERS } from '../utils/eventFilters.js'
import { EVENT_LEVELS, EVENT_TYPES } from '../utils/eventFormat.js'
import './EventFilters.css'

/**
 * Full filter form of the events list (T29y), shown in a bottom sheet that the header icon opens. It edits a draft
 * until she taps "Aplicar"; "Quitar filtros" resets everything.
 */
export default function EventFilters({ open, filters, onChange, onClose }) {
  const [draft, setDraft] = useState(filters)
  const [wasOpen, setWasOpen] = useState(false)

  // Start every opening from the applied filters (adjusting state during render, no effect needed)
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) setDraft(filters)
  }

  const apply = () => {
    onChange({ ...draft, city: draft.city.trim() })
    onClose()
  }
  const clear = () => {
    onChange(EMPTY_FILTERS)
    onClose()
  }

  return (
    <BottomSheet
      open={open}
      title="Filtros"
      onClose={onClose}
      footer={
        <div className="filters-sheet__actions">
          <Button variant="ghost" onClick={clear}>Quitar filtros</Button>
          <Button onClick={apply}>Aplicar</Button>
        </div>
      }
    >
      <div className="filters-sheet__fields">
        <Input id="ef-date" label="Fechas" as="select" value={draft.date} onChange={(e) => setDraft({ ...draft, date: e.target.value })}>
          {DATE_PRESETS.map((preset) => (
            <option key={preset.value} value={preset.value}>{preset.label}</option>
          ))}
        </Input>
        <Input id="ef-type" label="Tipo" as="select" value={draft.type} onChange={(e) => setDraft({ ...draft, type: e.target.value })}>
          <option value="">Todos los tipos</option>
          {Object.entries(EVENT_TYPES).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </Input>
        <Input id="ef-level" label="Nivel" as="select" value={draft.level} onChange={(e) => setDraft({ ...draft, level: e.target.value })}>
          <option value="">Todos los niveles</option>
          {Object.entries(EVENT_LEVELS).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </Input>
        <Input
          id="ef-city"
          label="Ciudad"
          value={draft.city}
          autoComplete="off"
          onChange={(e) => setDraft({ ...draft, city: e.target.value })}
        />
        <ToggleSwitch label="Solo mis quedadas" checked={draft.mine} onChange={(e) => setDraft({ ...draft, mine: e.target.checked })} />
      </div>
    </BottomSheet>
  )
}
