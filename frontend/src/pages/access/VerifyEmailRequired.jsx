import { useLocation, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import VerifyEmailPanel from "../../features/auth/components/VerifyEmailPanel.jsx";
import Button from "../../shared/forms/Button";
import "./VerifyEmail.css";

/** Where she lands when an action needs a verified email (403 EMAIL_NOT_VERIFIED, T24a2). Authenticated. */
export default function VerifyEmailRequired() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { state } = useLocation();

  return (
    <div className="verify-email">
      <h1 className="verify-email__title">{t("verifyEmail.title")}</h1>
      <p className="verify-email__text">{t("verifyEmail.required")}</p>
      <VerifyEmailPanel />
      <Button variant="ghost" onClick={() => navigate(state?.from || "/home", { replace: true })}>
        {t("common.backShort")}
      </Button>
    </div>
  );
}
