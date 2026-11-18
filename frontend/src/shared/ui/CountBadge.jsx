import "./CountBadge.css";

const MAX_SHOWN = 9;

/**
 * Unread counter pinned to the top-right corner of a header icon (T29aw, DESIGN §2).
 * Same component for every header counter: `dot` when only "there is something new" matters,
 * `number` (capped at «9+») when the amount helps. Decorative: the accessible name (with the
 * number) goes on the link that wraps the icon, e.g. "Notificaciones, 3 sin leer".
 */
export default function CountBadge({ count, variant = "number" }) {
  if (!(count > 0)) return null;
  if (variant === "dot") {
    return <span className="count-badge count-badge--dot" aria-hidden="true" />;
  }
  return (
    <span className="count-badge count-badge--number" aria-hidden="true">
      {count > MAX_SHOWN ? `${MAX_SHOWN}+` : count}
    </span>
  );
}
