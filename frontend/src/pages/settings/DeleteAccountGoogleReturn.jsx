import "./SettingsMenu.css";
import "./DeleteAccount.css";
import { useEffect, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { deleteAccountRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import { consumeReauthState } from "../../features/auth/utils/googleReauth.js";

const NOT_YOU = "No hemos podido confirmar que seas tú. Inténtalo de nuevo.";

/**
 * Where Google sends her back after confirming the deletion with a fresh login (T24e). It checks the `state` this tab
 * started, takes the `code` out of the address bar and sends it; the backend checks the nonce, the login time and the account.
 */
export default function DeleteAccountGoogleReturn() {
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
    const acceptable = !params.get("error") && Boolean(code) && consumeReauthState(state);
    (async () => {
      if (!acceptable) {
        setError(NOT_YOU);
        return;
      }
      try {
        const { scheduledFor } = await deleteAccountRequest({ googleCode: code });
        navigate("/account-deleted", { replace: true, state: { scheduledFor } });
        await logout().catch(() => {});
      } catch (failure) {
        setError(failure.status === 409
          ? "Eres la única administradora de una comunidad. Nombra a otra administradora antes de eliminar tu cuenta."
          : NOT_YOU);
      }
    })();
  }, [params, navigate, logout]);

  return (
    <div className="settings-menu">
      {error ? (
        <div className="delete-account__return">
          <p role="alert" className="delete-account__hint">{error}</p>
          <Button variant="outline" onClick={() => navigate("/settings/delete-account", { replace: true })}>Volver</Button>
        </div>
      ) : (
        <p className="delete-account__hint">Confirmando con Google…</p>
      )}
    </div>
  );
}
