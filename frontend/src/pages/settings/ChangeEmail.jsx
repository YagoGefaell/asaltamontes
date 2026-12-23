import "./SettingsMenu.css";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { requestEmailChangeRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import Input from "../../shared/forms/Input";
import { validators } from "../../utils/validation.js";
import i18n from "../../i18n/index.js";

function requestError(error) {
  switch (error.status) {
    case 403:
      return { field: "currentPassword", message: i18n.t("settings.changeEmail.wrongPassword") };
    case 409:
      return { form: i18n.t("settings.changeEmail.emailTaken") };
    case 429:
      return {
        form: error.retryAfter > 60
          ? i18n.t("settings.changeEmail.tooManyAttempts", { minutes: Math.ceil(error.retryAfter / 60) })
          : i18n.t("settings.changeEmail.wait"),
      };
    case 400:
      return { field: "newEmail", message: i18n.t("validation.emailInvalid") };
    default:
      return { form: i18n.t("common.linkError") };
  }
}

/** Ajustes → Seguridad → Cambiar email (T24b2). Nothing changes until she opens the link sent to the new address. */
export default function ChangeEmail() {
  const { t } = useTranslation();
  const { currentUser } = useAuth();
  const [newEmail, setNewEmail] = useState("");
  const [currentPassword, setCurrentPassword] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);
  const [sentTo, setSentTo] = useState("");

  const handleSubmit = async (event) => {
    event.preventDefault();
    const address = newEmail.trim().toLowerCase();
    setError("");
    const errors = {
      newEmail: validators.email(address) || "",
      currentPassword: currentPassword ? "" : t("settings.changeEmail.currentPasswordRequired"),
    };
    setFieldErrors(errors);
    if (errors.newEmail || errors.currentPassword) return;
    setSending(true);
    try {
      await requestEmailChangeRequest({ newEmail: address, currentPassword });
      setSentTo(address);
      setCurrentPassword("");
    } catch (requestFailure) {
      const { field, message, form } = requestError(requestFailure);
      setFieldErrors(field ? { [field]: message } : {});
      setError(form ?? "");
    } finally {
      setSending(false);
    }
  };

  if (sentTo) {
    return (
      <div className="settings-menu">
        <p>
          {t("settings.changeEmail.sent", {
            newEmail: sentTo,
            currentEmail: currentUser?.email ?? t("settings.changeEmail.yourCurrentEmail"),
          })}
        </p>
      </div>
    );
  }

  return (
    <div className="settings-menu">
      <form className="form" onSubmit={handleSubmit} noValidate>
        {currentUser?.email && <p>{t("settings.changeEmail.current", { email: currentUser.email })}</p>}
        <Input
          label={t("settings.changeEmail.newEmail")}
          id="new-email"
          type="email"
          autoComplete="email"
          value={newEmail}
          onChange={(event) => setNewEmail(event.target.value)}
          placeholder={t("common.emailPlaceholder")}
          error={fieldErrors.newEmail}
          required
        />
        <Input
          label={t("settings.changeEmail.currentPassword")}
          id="current-password"
          type="password"
          autoComplete="current-password"
          value={currentPassword}
          onChange={(event) => setCurrentPassword(event.target.value)}
          placeholder="••••••••••"
          error={fieldErrors.currentPassword}
          required
        />
        <FormError message={error} />
        <Button type="submit" loading={sending}>{t("common.sendLink")}</Button>
      </form>
    </div>
  );
}
