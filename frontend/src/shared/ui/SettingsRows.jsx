import "./SettingsRows.css";
import { Link } from "react-router-dom";
import ToggleSwitch from "./ToggleSwitch";

/** Settings list (DESIGN «Filas de Ajustes»): titled section with its rows in one box, separated by lines. */
export function SettingsGroup({ title, children }) {
  return (
    <section className="settings-group">
      {title && <h3 className="settings-group__title">{title}</h3>}
      <ul className="settings-group__list">{children}</ul>
    </section>
  );
}

/**
 * Row that opens another screen: the only kind with a chevron. `detail` is the current value, `danger` paints it red,
 * `state` goes with the navigation (e.g. the chat to open in Messages).
 */
export function SettingsLink({ to, label, detail, danger = false, state }) {
  const hasDetail = detail !== undefined && detail !== null && detail !== "";
  return (
    <li>
      <Link to={to} state={state} className={`settings-row${danger ? " settings-row--danger" : ""}`}>
        <span className="settings-row__text">{label}</span>
        {hasDetail && <span className="settings-row__detail">{detail}</span>}
        <span className="settings-row__chevron" aria-hidden="true">›</span>
      </Link>
    </li>
  );
}

/** Yes/no row: text on the left (up to 2 lines), fixed-width switch on the right. */
export function SettingsToggle({ label, description, checked, onChange }) {
  return (
    <li>
      <label className="settings-row">
        <span className="settings-row__text">
          {label}
          {description && <span className="settings-row__description">{description}</span>}
        </span>
        <ToggleSwitch as="span" checked={checked} onChange={onChange} ariaLabel={label} />
      </label>
    </li>
  );
}

/**
 * Row that only informs (no navigation): text on the left, the current value or a small text button on the right
 * («Quitar»). It is neither a link nor a switch, so it has no chevron and no hover. The button is red unless
 * `actionDanger` is false («Probar», T49c2).
 */
export function SettingsItem({
  label,
  description,
  detail,
  actionLabel,
  actionLabelFor,
  onAction,
  actionDisabled = false,
  actionDanger = true,
}) {
  return (
    <li>
      <div className="settings-row settings-row--static">
        <span className="settings-row__text">
          {label}
          {description && <span className="settings-row__description">{description}</span>}
        </span>
        {detail && <span className="settings-row__detail">{detail}</span>}
        {actionLabel && (
          <button
            type="button"
            className={`settings-row__button${actionDanger ? "" : " settings-row__button--neutral"}`}
            aria-label={actionLabelFor ? `${actionLabel} ${actionLabelFor}` : undefined}
            disabled={actionDisabled}
            onClick={onAction}
          >
            {actionLabel}
          </button>
        )}
      </div>
    </li>
  );
}

/** Pick-one row of an options screen: the chosen one carries a check, no chevron. */
export function SettingsOption({ label, selected, onSelect, disabled = false }) {
  return (
    <li>
      <button type="button" role="radio" aria-checked={selected} className="settings-row" disabled={disabled} onClick={onSelect}>
        <span className="settings-row__text">{label}</span>
        {selected && <span className="settings-row__check" aria-hidden="true">✓</span>}
      </button>
    </li>
  );
}

/** Direct action («Cerrar sesión»): text button without chevron, box or background, with a line saying what it does. */
export function SettingsAction({ label, description, danger = false, onClick }) {
  return (
    <div className="settings-action">
      <button type="button" className={`settings-action__button${danger ? " settings-action__button--danger" : ""}`} onClick={onClick}>
        {label}
      </button>
      {description && <p className="settings-action__description">{description}</p>}
    </div>
  );
}
