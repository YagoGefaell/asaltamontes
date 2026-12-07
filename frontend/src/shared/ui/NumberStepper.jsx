import { useId } from 'react'
import FormError from '../forms/FormError'
import './NumberStepper.css'

const round = (n) => Math.round(n * 10) / 10

/**
 * A number with − and + (UX-7: distance, places), that can also be typed. The value is text, like the other fields of
 * a form. `start` is the first value + gives when it is empty; with `emptyLabel`, − below `min` empties it (e.g.
 * «Sin límite») and the empty field shows that text; `placeholder` is the hint of an empty field without it.
 */
export default function NumberStepper({
  label, value, onChange, step = 1, min = 0, max = Infinity, start = min, emptyLabel, placeholder = emptyLabel, unit,
  inputMode = 'numeric', error,
  'aria-label': ariaLabel,
}) {
  const id = useId()
  const errorId = error ? `${id}-error` : undefined
  const text = String(value ?? '')
  const parsed = Number(text.replace(',', '.'))
  const current = text.trim() === '' || !Number.isFinite(parsed) ? null : parsed

  const minus = () => {
    if (current == null) return
    const next = round(current - step)
    if (next < min) onChange(emptyLabel ? '' : String(min))
    else onChange(String(Math.min(next, max)))
  }
  const plus = () => onChange(String(current == null ? start : Math.max(min, Math.min(round(current + step), max))))

  return (
    <div className="number-stepper">
      <label className="number-stepper__label" htmlFor={id}>{label}</label>
      <div className="number-stepper__box">
        <input
          id={id}
          className="number-stepper__input"
          type="text"
          inputMode={inputMode}
          value={text}
          placeholder={placeholder}
          aria-label={ariaLabel}
          aria-describedby={errorId}
          aria-invalid={error ? true : undefined}
          onChange={(e) => onChange(e.target.value)}
        />
        {unit && current != null && <span className="number-stepper__unit" aria-hidden="true">{unit}</span>}
        <span className="number-stepper__buttons">
          <button type="button" aria-label={`Menos ${label.toLowerCase()}`} onClick={minus} disabled={current == null}>−</button>
          <button type="button" aria-label={`Más ${label.toLowerCase()}`} onClick={plus} disabled={current != null && current >= max}>+</button>
        </span>
      </div>
      <FormError message={error} id={errorId} />
    </div>
  )
}
