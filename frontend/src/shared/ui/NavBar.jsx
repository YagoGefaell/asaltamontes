import { useState } from "react";
import { Link, NavLink } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { FaHome, FaUsers, FaUser, FaCalendarAlt, FaPlus } from "react-icons/fa";
import { FiCalendar, FiChevronRight, FiImage } from "react-icons/fi";
import BottomSheet from "./BottomSheet.jsx";
import "./NavBar.css";

const TABS = [
  { to: "/home", label: "nav.home", icon: <FaHome aria-hidden="true" /> },
  { to: "/events", label: "nav.events", icon: <FaCalendarAlt aria-hidden="true" /> },
  null, // «+ Crear» in the middle (T63, D-052.10)
  { to: "/communities", label: "nav.communities", icon: <FaUsers aria-hidden="true" /> },
  { to: "/me", label: "nav.profile", icon: <FaUser aria-hidden="true" /> },
];

// What can be created, each with its icon and one line (UX-9); title and description are dictionary keys. Achievements and questions come with their phases
const CREATE_OPTIONS = [
  { to: "/events/new", title: "nav.createEvent", description: "nav.createEventHint", icon: <FiCalendar aria-hidden="true" />, main: true },
  { to: "/posts/new", title: "nav.createPost", description: "nav.createPostHint", icon: <FiImage aria-hidden="true" /> },
];

/** The sheet of «+ Crear»: the event first, so creating one is two taps from any screen with the bar (Q-1). */
export function CreateSheet({ open, onClose }) {
  const { t } = useTranslation();
  return (
    <BottomSheet open={open} title={t("nav.create")} onClose={onClose}>
      <ul className="create-sheet">
        {CREATE_OPTIONS.map(({ to, title, description, icon, main }) => (
          <li key={to}>
            <Link to={to} className={`create-sheet__option${main ? " create-sheet__option--main" : ""}`} onClick={onClose}>
              <span className="create-sheet__icon">{icon}</span>
              <span className="create-sheet__text">
                <span className="create-sheet__title">{t(title)}</span>
                <span className="create-sheet__description">{t(description)}</span>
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
  const { t } = useTranslation();
  const [creating, setCreating] = useState(false);
  return (
    <>
      <nav className="bottom-nav" aria-label={t("nav.main")}>
        {TABS.map((tab) =>
          tab ? (
            <NavLink key={tab.to} to={tab.to} aria-label={t(tab.label)} className={({ isActive }) => (isActive ? "active" : "")}>
              {tab.icon}
            </NavLink>
          ) : (
            <button
              key="create"
              type="button"
              className="bottom-nav__create"
              aria-label={t("nav.create")}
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
