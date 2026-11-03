import { useState } from "react";
import { Link } from "react-router-dom";
import Button from "../../shared/forms/Button.jsx";
import "./Legal.css";

// Kept by storage.clearAppData (DEVICE_KEYS in utils/helpers.js): rename it in both places
const KEY = "asaltamontes.cookieNoticeSeen";

// Storage can throw (private window, blocked site data): the notice then simply shows again next time
function wasSeen() {
  try {
    return window.localStorage.getItem(KEY) === "1";
  } catch {
    return false;
  }
}

/** Informative notice (only technical cookies are used, so there is nothing to consent to). A bar fixed at the bottom, over the screen, until she closes it. */
export default function CookieNotice() {
  const [visible, setVisible] = useState(() => !wasSeen());
  if (!visible) return null;

  const close = () => {
    try {
      window.localStorage.setItem(KEY, "1");
    } catch {
      /* the decision just is not remembered */
    }
    setVisible(false);
  };

  return (
    <aside className="cookie-notice" aria-label="Aviso de cookies">
      <p>
        Solo usamos cookies técnicas, necesarias para mantener tu sesión. Sin publicidad ni seguimiento.{" "}
        <Link to="/legal/cookies">Más información</Link>
      </p>
      <Button variant="outline" size="small" onClick={close}>Entendido</Button>
    </aside>
  );
}
