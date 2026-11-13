import "./SettingsMenu.css";
import "./DeleteAccount.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { deleteAccountRequest, startGoogleReauthRequest } from "../../features/auth/services/auth.service.js";
import { rememberReauthState } from "../../features/auth/utils/googleReauth.js";
import Button from "../../shared/forms/Button";
import Input from "../../shared/forms/Input";
import ConfirmSheet from "../../shared/ui/ConfirmSheet";

const NOT_YOU = "No hemos podido confirmar que seas tú. Inténtalo de nuevo.";

function deletionError(error) {
  switch (error.status) {
    case 403:
      return NOT_YOU;
    case 409:
      return "Eres la única administradora de una comunidad. Nombra a otra administradora antes de eliminar tu cuenta.";
    case 429:
      return error.retryAfter > 60
        ? `Has hecho muchos intentos. Inténtalo de nuevo en ${Math.ceil(error.retryAfter / 60)} min.`
        : "Espera un momento antes de volver a intentarlo.";
    default:
      return "No se ha podido eliminar la cuenta. Inténtalo de nuevo.";
  }
}

/** Ajustes → Seguridad → Eliminar cuenta (T24c2). 14 days of grace; she confirms with her password or, if she only uses Google, with a fresh Google login. */
export default function DeleteAccount() {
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
      setError(failure.status === 429 ? deletionError(failure) : "No se ha podido abrir Google. Inténtalo de nuevo.");
      setWorking(false);
    }
  };

  const handleStart = (event) => {
    event.preventDefault();
    if (usesPassword && !password) {
      setFieldError("Escribe tu contraseña para confirmar");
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
        <p>
          Tu cuenta se desactivará y se ocultará al momento: nadie podrá ver tu perfil, las publicaciones de tu perfil ni tus quedadas.
          Si vuelves a iniciar sesión en los próximos 14 días, se recupera. Pasado ese plazo se borra para siempre.
        </p>
        <div>
          <p className="delete-account__subtitle">Qué se borra</p>
          <ul className="delete-account__list">
            <li>Tu perfil, tu foto, tus seguidoras y a quién sigues.</li>
            <li>Las publicaciones de tu perfil, tus comentarios y tus «me gusta».</li>
            <li>Las quedadas que organizas (se cancelan y avisamos a las asistentes) y tu plaza en las demás.</li>
            <li>Tu pertenencia a comunidades y grupos; tus mensajes se conservan como «Usuaria eliminada».</li>
            <li>Lo que publicaste en una comunidad se queda en ella, firmado por la comunidad.</li>
          </ul>
        </div>
        {usesPassword ? (
          <Input
            label="Contraseña"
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
          <p className="delete-account__hint">Para confirmar, te pediremos que vuelvas a iniciar sesión con Google.</p>
        )}
        <Button type="submit" variant="danger">Eliminar mi cuenta</Button>
      </form>
      <ConfirmSheet
        open={confirming}
        title="¿Eliminar tu cuenta?"
        message="Se desactiva ahora y se borra para siempre en 14 días. Cerraremos tu sesión en todos los dispositivos."
        confirmLabel="Eliminar mi cuenta"
        destructive
        loading={working}
        error={error}
        onConfirm={handleConfirm}
        onCancel={closeSheet}
      />
    </div>
  );
}
