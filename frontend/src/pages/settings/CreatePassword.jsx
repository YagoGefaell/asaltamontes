import "./SettingsMenu.css";
import "./DeleteAccount.css";
import { useEffect, useState } from "react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import i18n from "../../i18n/index.js";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { createPasswordRequest, startPasswordGoogleReauthRequest } from "../../features/auth/services/auth.service.js";
import { REAUTH_CREATE_PASSWORD, rememberReauthState } from "../../features/auth/utils/googleReauth.js";
import { renewPushDevice } from "../../features/push/webPush.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import Input from "../../shared/forms/Input";
import { validators } from "../../utils/validation.js";

const mismatch = () => i18n.t("validation.passwordMismatch");

/**
 * Ajustes → Seguridad → Crear contraseña (T24g). A Google-only account first confirms it is her with a fresh Google
 * login (T24e flow); Google comes back with a code that only lives in memory, and then she chooses the password.
 */
export default function CreatePassword() {
  const { t } = useTranslation();
  const { currentUser, setCurrentUser } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [googleCode, setGoogleCode] = useState(location.state?.googleCode ?? null);
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState("");
  const [working, setWorking] = useState(false);

  // The code stays in this component only: out of the history entry, so going back or reloading does not keep it
  useEffect(() => {
    if (location.state?.googleCode && currentUser?.hasPassword !== true) navigate(location.pathname, { replace: true, state: null });
  }, [location.state, location.pathname, navigate, currentUser]);

  // She already has one: changing it is the other screen (T24f)
  if (currentUser?.hasPassword === true) return <Navigate to="/settings/password" replace />;

  const handleConfirm = async () => {
    setWorking(true);
    setError("");
    try {
      const { url, state } = await startPasswordGoogleReauthRequest();
      rememberReauthState(state, REAUTH_CREATE_PASSWORD);
      window.location.assign(url);
    } catch (failure) {
      setError(failure.status === 429
        ? t("emailLink.tooManyAttempts")
        : t("settings.googleOpenError"));
      setWorking(false);
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError("");
    const errors = {
      password: validators.password(password) || "",
      confirmPassword: password !== confirmPassword ? mismatch() : "",
    };
    setFieldErrors(errors);
    if (errors.password || errors.confirmPassword) return;
    setWorking(true);
    try {
      await createPasswordRequest({ password, confirmPassword, googleCode });
      setCurrentUser?.((prev) => (prev ? { ...prev, hasPassword: true } : prev));
      // The server dropped every push device with the other sessions (BUG-202): this one, if subscribed, signs up again
      renewPushDevice().catch(() => {});
      navigate("/settings/security", { replace: true });
    } catch (failure) {
      if (failure.status === 403) {
        // The code is spent or too old: back to the first step
        setGoogleCode(null);
        setError(t("settings.createPassword.notYou"));
      } else if (failure.status === 409 && failure.errors?.confirmPassword) {
        setFieldErrors({ confirmPassword: mismatch() });
      } else if (failure.status === 409) {
        navigate("/settings/password", { replace: true });
      } else if (failure.status === 429) {
        setError(t("emailLink.tooManyAttempts"));
      } else {
        setError(t("settings.createPassword.error"));
      }
    } finally {
      setWorking(false);
    }
  };

  if (!googleCode) {
    return (
      <div className="settings-menu">
        <form
          className="form"
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            handleConfirm();
          }}
        >
          <p className="delete-account__hint">
            {t("settings.createPassword.intro")}
          </p>
          <FormError message={error} />
          <Button type="submit" loading={working}>{t("settings.createPassword.confirmGoogle")}</Button>
        </form>
      </div>
    );
  }

  return (
    <div className="settings-menu">
      <form className="form" onSubmit={handleSubmit} noValidate>
        <p className="delete-account__hint">{t("settings.createPassword.confirmed")}</p>
        <Input
          label={t("common.password")}
          id="create-password"
          type="password"
          autoComplete="new-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          placeholder="••••••••••"
          error={fieldErrors.password}
          required
        />
        <Input
          label={t("resetPassword.repeatPassword")}
          id="create-confirm-password"
          type="password"
          autoComplete="new-password"
          value={confirmPassword}
          onChange={(event) => setConfirmPassword(event.target.value)}
          placeholder="••••••••••"
          error={fieldErrors.confirmPassword}
          required
        />
        <p className="delete-account__hint">{t("settings.createPassword.sessionsHint")}</p>
        <FormError message={error} />
        <Button type="submit" loading={working}>{t("settings.titles.createPassword")}</Button>
      </form>
    </div>
  );
}
