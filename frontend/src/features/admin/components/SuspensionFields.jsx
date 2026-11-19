import Input from '../../../shared/forms/Input.jsx'
import { Chip } from '../../../shared/ui/Chip.jsx'

import { MAX_SUSPENSION_DAYS } from '../utils/suspension.js'

const DAY_SHORTCUTS = [1, 7, 30]

/**
 * How long a suspension lasts: shortcuts, «Permanente» or a number of days. Shared by the report (T23c3) and the user
 * detail (D-044), so both suspend the same way.
 */
export default function SuspensionFields({ days, permanent, onDaysChange, onPermanentChange, idPrefix = 'admin-suspend' }) {
  return (
    <>
      <div className="admin-duration" role="group" aria-label="Duración de la suspensión">
        {DAY_SHORTCUTS.map((value) => (
          <Chip
            key={value}
            selected={!permanent && days === String(value)}
            onClick={() => { onPermanentChange(false); onDaysChange(String(value)) }}
          >
            {value === 1 ? '1 día' : `${value} días`}
          </Chip>
        ))}
        <Chip selected={permanent} onClick={() => onPermanentChange(true)}>Permanente</Chip>
      </div>
      {!permanent && (
        <Input
          id={`${idPrefix}-days`}
          label="Días"
          type="number"
          inputMode="numeric"
          min={1}
          max={MAX_SUSPENSION_DAYS}
          value={days}
          onChange={(event) => onDaysChange(event.target.value)}
        />
      )}
    </>
  )
}
