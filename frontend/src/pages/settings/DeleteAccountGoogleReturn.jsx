import "./SettingsMenu.css";
import "./DeleteAccount.css";
import { useEffect, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import i18n from "../../i18n/index.js";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { deleteAccountRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import { lastAdminMessage } from "../../features/auth/utils/accountDeletion.js";
import { consumeReauthPurpose, REAUTH_CREATE_PASSWORD, REAUTH_DELETE_ACCOUNT } from "../../features/auth/utils/googleReauth.js";

const notYou = () => i18n.t("settings.deleteAccount.notYou");

/**
 * Where Google sends her back after confirming with a fresh login: the deletion (T24e) or, since T24g, creating a
 * password (Google only knows this one address). Only what this tab started runs. It checks the `state` this tab
 * started, takes the `code` out of the address bar and sends it; the backend checks the nonce, the login time and the account.
 */
export default function DeleteAccountGoogleReturn() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { logout } = useAuth();
  const [params] = useSearchParams();
  const [error, setError] = useState("");
  const started = useRef(false);

  useEffect(() => {
    if (started.current) return;
    started.current = true;
    const code = params.get("code");
    const state = params.get("state");
    // The code is single-use and sensitive: out of the address bar and the history right away
    window.history.replaceState(null, "", window.location.pathname);
    const purpose = consumeReauthPurpose(state);
    const acceptable = !params.get("error") && Boolean(code) && purpose !== null;
    if (acceptable && purpose === REAUTH_CREATE_PASSWORD) {
      // The code only travels in memory (router state), never in the address bar
      navigate("/settings/password/create", { replace: true, state: { googleCode: code } });
      return;
    }
    (async () => {
      if (!acceptable || purpose !== REAUTH_DELETE_ACCOUNT) {
        setError(notYou());
        return;
      }
      try {
        const { scheduledFor } = await deleteAccountRequest({ googleCode: code });
        navigate("/account-deleted", { replace: true, state: { scheduledFor } });
        await logout().catch(() => {});
      } catch (failure) {
        setError(failure.status === 409 ? lastAdminMessage() : notYou());
      }
    })();
  }, [params, navigate, logout]);

  return (
    <div className="settings-menu">
      {error ? (
        <div className="delete-account__return">
          <p role="alert" className="delete-account__hint">{error}</p>
          <Button variant="outline" onClick={() => navigate("/settings/delete-account", { replace: true })}>{t("common.backShort")}</Button>
        </div>
      ) : (
        <p className="delete-account__hint">{t("settings.deleteAccount.confirmingGoogle")}</p>
      )}
    </div>
  );
}
