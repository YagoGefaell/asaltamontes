import "./SettingsMenu.css";
import { useState } from "react";
import { Navigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { forgotPasswordRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import i18n from "../../i18n/index.js";

function requestError(error) {
  if (error.status === 429) {
    return error.retryAfter > 60
      ? i18n.t("common.tooManyLinks", { minutes: Math.ceil(error.retryAfter / 60) })
      : i18n.t("common.waitForLink");
  }
  return i18n.t("common.linkError");
}

/**
 * Ajustes → Seguridad → Cambiar contraseña (T24f). Sends the reset link of «¿Olvidaste tu contraseña?» (T24b) to the
 * address of the account, so the new password is chosen on /reset-password and every session is closed afterwards.
 */
export default function ChangePassword() {
  const { t } = useTranslation();
  const { currentUser } = useAuth();
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);
  const email = currentUser?.email;

  // Google-only accounts have no password to change: they create one (T24g)
  if (currentUser?.hasPassword === false) {
    return <Navigate to="/settings/password/create" replace />;
  }

  const handleSend = async () => {
    if (!email) return;
    setError("");
    setSending(true);
    try {
      await forgotPasswordRequest(email);
      setSent(true);
    } catch (requestFailure) {
      setError(requestError(requestFailure));
    } finally {
      setSending(false);
    }
  };

  if (sent) {
    return (
      <div className="settings-menu">
        <p>{t("settings.changePassword.sent", { email })}</p>
      </div>
    );
  }

  return (
    <div className="settings-menu">
      <div className="form">
        <p>{t("settings.changePassword.intro", { email: email ?? t("settings.changePassword.yourEmail") })}</p>
        <FormError message={error} />
        <Button type="button" onClick={handleSend} loading={sending} disabled={!email}>{t("common.sendLink")}</Button>
      </div>
    </div>
  );
}
