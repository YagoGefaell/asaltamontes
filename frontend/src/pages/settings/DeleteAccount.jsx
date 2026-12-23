import "./SettingsMenu.css";
import "./DeleteAccount.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import i18n from "../../i18n/index.js";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { deleteAccountRequest, startGoogleReauthRequest } from "../../features/auth/services/auth.service.js";
import { rememberReauthState } from "../../features/auth/utils/googleReauth.js";
import { lastAdminMessage } from "../../features/auth/utils/accountDeletion.js";
import Button from "../../shared/forms/Button";
import Input from "../../shared/forms/Input";
import ConfirmSheet from "../../shared/ui/ConfirmSheet";

function deletionError(error) {
  switch (error.status) {
    case 403:
      return i18n.t("settings.deleteAccount.notYou");
    case 409:
      return lastAdminMessage();
    case 429:
      return error.retryAfter > 60
        ? i18n.t("settings.changeEmail.tooManyAttempts", { minutes: Math.ceil(error.retryAfter / 60) })
        : i18n.t("settings.changeEmail.wait");
    default:
      return i18n.t("settings.deleteAccount.error");
  }
}

/** Ajustes → Seguridad → Eliminar cuenta (T24c2). 14 days of grace; she confirms with her password or, if she only uses Google, with a fresh Google login. */
export default function DeleteAccount() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { currentUser, logout } = useAuth();
  const usesPassword = currentUser?.hasPassword !== false;
  const [password, setPassword] = useState("");
  const [fieldError, setFieldError] = useState("");
  const [confirming, setConfirming] = useState(false);
  const [working, setWorking] = useState(false);
  const [error, setError] = useState("");

  const submit = async (credentials) => {
    setWorking(true);
    setError("");
    try {
      const { scheduledFor } = await deleteAccountRequest(credentials);
      // Go to the farewell first: closing the session before would bounce her to the access page
      navigate("/account-deleted", { replace: true, state: { scheduledFor } });
      await logout().catch(() => {});
    } catch (failure) {
      setError(deletionError(failure));
      setWorking(false);
    }
  };

  // Google-only (T24e): the backend builds the Google URL (fresh login, one-use nonce); she goes there and comes back to
  // /settings/delete-account/google-return, which sends the code. A full redirect: pop-ups misbehave in an installed PWA.
  const startGoogle = async () => {
    setWorking(true);
    setError("");
    try {
      const { url, state } = await startGoogleReauthRequest();
      rememberReauthState(state);
      window.location.assign(url);
    } catch (failure) {
      setError(failure.status === 429 ? deletionError(failure) : t("settings.googleOpenError"));
      setWorking(false);
    }
  };

  const handleStart = (event) => {
    event.preventDefault();
    if (usesPassword && !password) {
      setFieldError(t("settings.deleteAccount.passwordRequired"));
      return;
    }
    setFieldError("");
    setError("");
    setConfirming(true);
  };

  const handleConfirm = () => {
    if (usesPassword) {
      submit({ password });
    } else {
      startGoogle();
    }
  };

  const closeSheet = () => {
    if (working) return;
    setConfirming(false);
    setError("");
    setPassword(""); // do not keep it in memory once she backs out
  };

  return (
    <div className="settings-menu">
      <form className="form" onSubmit={handleStart} noValidate>
        <p>{t("settings.deleteAccount.intro")}</p>
        <div>
          <p className="delete-account__subtitle">{t("settings.deleteAccount.whatGoes")}</p>
          <ul className="delete-account__list">
            <li>{t("settings.deleteAccount.goesProfile")}</li>
            <li>{t("settings.deleteAccount.goesPosts")}</li>
            <li>{t("settings.deleteAccount.goesEvents")}</li>
            <li>{t("settings.deleteAccount.goesCommunities")}</li>
            <li>{t("settings.deleteAccount.staysCommunityPosts")}</li>
          </ul>
        </div>
        {usesPassword ? (
          <Input
            label={t("common.password")}
            id="delete-password"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            placeholder="••••••••••"
            error={fieldError}
            required
          />
        ) : (
          <p className="delete-account__hint">{t("settings.deleteAccount.googleHint")}</p>
        )}
        <Button type="submit" variant="danger">{t("settings.deleteAccount.submit")}</Button>
      </form>
      <ConfirmSheet
        open={confirming}
        title={t("settings.deleteAccount.confirmTitle")}
        message={t("settings.deleteAccount.confirmText")}
        confirmLabel={t("settings.deleteAccount.submit")}
        destructive
        loading={working}
        error={error}
        onConfirm={handleConfirm}
        onCancel={closeSheet}
      />
    </div>
  );
}
