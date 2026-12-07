import { useEffect, useState } from "react";
import { Link, NavLink } from "react-router-dom";
import { FaHome, FaUsers, FaUser, FaCalendarAlt, FaPlus } from "react-icons/fa";
import { FiCalendar, FiChevronRight, FiImage, FiRepeat } from "react-icons/fi";
import BottomSheet from "./BottomSheet.jsx";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { getMyLastEventRequest } from "../../features/events/services/events.service.js";
import "./NavBar.css";

const TABS = [
  { to: "/home", label: "Inicio", icon: <FaHome aria-hidden="true" /> },
  { to: "/events", label: "Quedadas", icon: <FaCalendarAlt aria-hidden="true" /> },
  null, // «+ Crear» in the middle (T63, D-052.10)
  { to: "/communities", label: "Comunidades", icon: <FaUsers aria-hidden="true" /> },
  { to: "/me", label: "Perfil", icon: <FaUser aria-hidden="true" /> },
];

// What can be created, each with its icon and one line (UX-9). Achievements and questions come with their phases
const CREATE_OPTIONS = [
  { to: "/events/new", title: "Quedada", description: "Organiza una salida y que se apunten", icon: <FiCalendar aria-hidden="true" />, main: true },
  { to: "/posts/new", title: "Publicación", description: "Comparte una foto o cuenta algo", icon: <FiImage aria-hidden="true" /> },
];

/**
 * Her last event, read when the sheet opens (T64b). The one read before stays while it is read again, so the sheet
 * does not jump after the first time.
 */
function useLastEvent(open) {
  const username = useAuth()?.currentUser?.username;
  const [lastEvent, setLastEvent] = useState(null);
  useEffect(() => {
    if (!open || !username) return undefined;
    let active = true;
    getMyLastEventRequest(username)
      .then((event) => active && setLastEvent(event))
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [open, username]);
  return lastEvent;
}

/**
 * The sheet of «+ Crear»: the event first, so creating one is two taps from any screen with the bar (Q-1). Right after
 * it, «Repetir la última» with the title of her last event (T64b).
 */
export function CreateSheet({ open, onClose }) {
  const lastEvent = useLastEvent(open);
  const options = lastEvent
    ? [
        CREATE_OPTIONS[0],
        { to: `/events/new?repeat=${encodeURIComponent(lastEvent.id)}`, title: "Repetir la última", description: lastEvent.title, icon: <FiRepeat aria-hidden="true" />, oneLine: true },
        ...CREATE_OPTIONS.slice(1),
      ]
    : CREATE_OPTIONS;
  return (
    <BottomSheet open={open} title="Crear" onClose={onClose}>
      <ul className="create-sheet">
        {options.map(({ to, title, description, icon, main, oneLine }) => (
          <li key={to}>
            <Link to={to} className={`create-sheet__option${main ? " create-sheet__option--main" : ""}`} onClick={onClose}>
              <span className="create-sheet__icon">{icon}</span>
              <span className="create-sheet__text">
                <span className="create-sheet__title">{title}</span>
                <span className={`create-sheet__description${oneLine ? " create-sheet__description--one-line" : ""}`}>{description}</span>
              </span>
              {main && <FiChevronRight className="create-sheet__chevron" aria-hidden="true" />}
            </Link>
          </li>
        ))}
      </ul>
    </BottomSheet>
  );
}

/**
 * Bottom bar (T63, D-052.10, D-053.1): Inicio · Quedadas · + · Comunidades · Perfil, only icons with their accessible
 * names. The search moved to the header of Inicio, Quedadas and Comunidades.
 */
const Navbar = () => {
  const [creating, setCreating] = useState(false);
  return (
    <>
      <nav className="bottom-nav" aria-label="Navegación principal">
        {TABS.map((tab) =>
          tab ? (
            <NavLink key={tab.to} to={tab.to} aria-label={tab.label} className={({ isActive }) => (isActive ? "active" : "")}>
              {tab.icon}
            </NavLink>
          ) : (
            <button
              key="create"
              type="button"
              className="bottom-nav__create"
              aria-label="Crear"
              aria-haspopup="dialog"
              onClick={() => setCreating(true)}
            >
              <span className="bottom-nav__plus">
                <FaPlus aria-hidden="true" />
              </span>
            </button>
          ),
        )}
      </nav>
      <CreateSheet open={creating} onClose={() => setCreating(false)} />
    </>
  );
};

export default Navbar;
