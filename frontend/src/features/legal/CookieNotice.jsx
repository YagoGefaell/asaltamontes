import { useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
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
  const { t } = useTranslation();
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
    <aside className="cookie-notice" aria-label={t("legal.cookieNotice")}>
      <p>
        {t("legal.cookieText")}{" "}
        <Link to="/legal/cookies">{t("legal.cookieMore")}</Link>
      </p>
      <Button variant="outline" size="small" onClick={close}>{t("legal.cookieOk")}</Button>
    </aside>
  );
}
