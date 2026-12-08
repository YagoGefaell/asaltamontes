import { Link } from "react-router-dom";
import "./EmptyNote.css";

/**
 * Empty list as one short grey line and, if there is something to do, a link to it (T86b, D-053.2, D-069): «Aún no hay
 * quedadas. Sé la primera en organizar una». No icon, no explanation. `to` makes the action a link; `onAction`, a button
 * that looks like one (for actions that open something in the same screen).
 */
export default function EmptyNote({ text, actionLabel, to, onAction, className = "" }) {
  let action = null;
  if (actionLabel && to) action = <Link to={to} className="empty-note__action">{actionLabel}</Link>;
  else if (actionLabel && onAction) {
    action = <button type="button" className="empty-note__action" onClick={onAction}>{actionLabel}</button>;
  }
  return (
    <p className={["empty-note", className].filter(Boolean).join(" ")}>
      {text}
      {action && " "}
      {action}
    </p>
  );
}
