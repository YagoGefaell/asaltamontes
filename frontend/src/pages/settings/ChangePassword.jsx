import "./SettingsMenu.css";
import { useState } from "react";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { forgotPasswordRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";

function requestError(error) {
  if (error.status === 429) {
    return error.retryAfter > 60
      ? `Has pedido muchos enlaces. Inténtalo de nuevo en ${Math.ceil(error.retryAfter / 60)} min.`
      : "Espera un momento antes de pedir otro enlace.";
  }
  return "No se ha podido enviar el enlace. Inténtalo de nuevo.";
}

/**
 * Ajustes → Seguridad → Cambiar contraseña (T24f). Sends the reset link of «¿Olvidaste tu contraseña?» (T24b) to the
 * address of the account, so the new password is chosen on /reset-password and every session is closed afterwards.
 */
export default function ChangePassword() {
  const { currentUser } = useAuth();
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);
  const email = currentUser?.email;

  // Google-only accounts have no password: the backend would only send a notice without a link
  if (currentUser?.hasPassword === false) {
    return (
      <div className="settings-menu">
        <p>
          Entras con Google, así que tu cuenta no tiene contraseña en Asaltamontes. Para cambiar cómo accedes,
          hazlo desde tu cuenta de Google.
        </p>
      </div>
    );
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
        <p>
          Te hemos enviado un enlace a {email}. Ábrelo para elegir tu contraseña nueva; es válido durante 30 minutos.
          Hasta entonces sigues usando la actual.
        </p>
      </div>
    );
  }

  return (
    <div className="settings-menu">
      <div className="form">
        <p>
          Te enviaremos a {email ?? "tu email"} un enlace para elegir una contraseña nueva. Al cambiarla se cerrará la
          sesión en todos tus dispositivos.
        </p>
        <FormError message={error} />
        <Button type="button" onClick={handleSend} loading={sending} disabled={!email}>Enviar enlace</Button>
      </div>
    </div>
  );
}
