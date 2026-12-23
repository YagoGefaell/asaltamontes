import { useLocation, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import Button from "../../shared/forms/Button";
import "./VerifyEmail.css";
import { intlLocale } from "../../i18n/locale.js";

function formatDate(iso) {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleDateString(intlLocale(), { day: "numeric", month: "long", year: "numeric" });
}

/** Farewell after asking to delete the account (T24c2). Public: the session is already closed. */
export default function AccountDeleted() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const date = formatDate(useLocation().state?.scheduledFor);

  return (
    <div className="verify-email">
      <h1 className="verify-email__title">{t("accountDeleted.title")}</h1>
      <p className="verify-email__text">
        {date ? t("accountDeleted.textOn", { date }) : t("accountDeleted.text")}
      </p>
      <p className="verify-email__text">
        {t("accountDeleted.undo")}
      </p>
      <Button onClick={() => navigate("/access", { replace: true })}>{t("accountDeleted.back")}</Button>
    </div>
  );
}
