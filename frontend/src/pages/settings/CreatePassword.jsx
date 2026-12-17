import "./SettingsMenu.css";
import "./DeleteAccount.css";
import { useEffect, useState } from "react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { createPasswordRequest, startPasswordGoogleReauthRequest } from "../../features/auth/services/auth.service.js";
import { REAUTH_CREATE_PASSWORD, rememberReauthState } from "../../features/auth/utils/googleReauth.js";
import { renewPushDevice } from "../../features/push/webPush.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import Input from "../../shared/forms/Input";
import { validators } from "../../utils/validation.js";

const MISMATCH = "Las contraseñas no coinciden";
const NOT_YOU = "No hemos podido confirmar que seas tú. Vuelve a confirmar con Google.";

/**
 * Ajustes → Seguridad → Crear contraseña (T24g). A Google-only account first confirms it is her with a fresh Google
 * login (T24e flow); Google comes back with a code that only lives in memory, and then she chooses the password.
 */
export default function CreatePassword() {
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
        ? "Demasiados intentos. Inténtalo de nuevo en unos minutos."
        : "No se ha podido abrir Google. Inténtalo de nuevo.");
      setWorking(false);
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError("");
    const errors = {
      password: validators.password(password) || "",
      confirmPassword: password !== confirmPassword ? MISMATCH : "",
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
        setError(NOT_YOU);
      } else if (failure.status === 409 && failure.errors?.confirmPassword) {
        setFieldErrors({ confirmPassword: MISMATCH });
      } else if (failure.status === 409) {
        navigate("/settings/password", { replace: true });
      } else if (failure.status === 429) {
        setError("Demasiados intentos. Inténtalo de nuevo en unos minutos.");
      } else {
        setError("No se ha podido crear la contraseña. Inténtalo de nuevo.");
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
            Entras con Google. Si creas una contraseña, también podrás entrar con tu nombre de usuaria y esa contraseña.
            Primero confirma con Google que eres tú.
          </p>
          <FormError message={error} />
          <Button type="submit" loading={working}>Confirmar con Google</Button>
        </form>
      </div>
    );
  }

  return (
    <div className="settings-menu">
      <form className="form" onSubmit={handleSubmit} noValidate>
        <p className="delete-account__hint">Ya has confirmado que eres tú. Elige tu contraseña.</p>
        <Input
          label="Contraseña"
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
          label="Repite la contraseña"
          id="create-confirm-password"
          type="password"
          autoComplete="new-password"
          value={confirmPassword}
          onChange={(event) => setConfirmPassword(event.target.value)}
          placeholder="••••••••••"
          error={fieldErrors.confirmPassword}
          required
        />
        <p className="delete-account__hint">Cerraremos tu sesión en los demás dispositivos y te avisaremos por email.</p>
        <FormError message={error} />
        <Button type="submit" loading={working}>Crear contraseña</Button>
      </form>
    </div>
  );
}
