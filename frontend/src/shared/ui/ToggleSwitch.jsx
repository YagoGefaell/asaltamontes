import "./ToggleSwitch.css";

/**
 * Switch. `as="span"` lets a settings row (itself a label) wrap it; `ariaLabel` names it when it has no visible text.
 */
export default function ToggleSwitch({ checked, onChange, label, ariaLabel, as = "label" }) {
  const Tag = as;
  return (
    <Tag className="toggle-switch">
      <input type="checkbox" checked={checked} onChange={onChange} aria-label={ariaLabel} />
      <span className="slider" />
      {label && <span className="label-text">{label}</span>}
    </Tag>
  );
}
