import { useNavigate, useSearchParams } from "react-router-dom";
import RegisterForm from "../../features/auth/components/RegisterForm.jsx";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import Input from "../../shared/forms/Input.jsx";
import { useEffect, useState } from "react";
import { useRegistrationMode } from "../../features/auth/hooks/useRegistrationMode.js";
import { isInviteError } from "../../features/auth/services/auth.service.js";
import { REGISTER_RULES, validateForm } from "../../utils/validation.js";
import "./Register.css";

// One neutral message for every cause (missing, expired, used up, revoked): it must not reveal which
const INVITE_INVALID_MESSAGE = "Código no válido o caducado";
const INVITE_REQUIRED_MESSAGE = "Escribe tu código de invitación para crear la cuenta.";

const Register = () => {
  const navigate = useNavigate();
  const { register, loginWithGoogle } = useAuth();

  const mode = useRegistrationMode();
  const [searchParams, setSearchParams] = useSearchParams();
  // Invitation link (?invite=CODE): fills the field and leaves the code out of the address bar
  const [inviteCode, setInviteCode] = useState(() => searchParams.get("invite") ?? "");
  const [inviteError, setInviteError] = useState("");
  const [googleError, setGoogleError] = useState("");
  const showInvite = mode === "INVITE_ONLY" || inviteCode !== "";

  useEffect(() => {
    if (!searchParams.has("invite")) return;
    const next = new URLSearchParams(searchParams);
    next.delete("invite");
    setSearchParams(next, { replace: true });
  }, [searchParams, setSearchParams]);

  const cleanCode = () => inviteCode.replace(/\s+/g, "");

  // Returns false (and says why) when the mode needs a code and there is none
  const checkInvite = () => {
    if (mode === "INVITE_ONLY" && !cleanCode()) {
      setInviteError(INVITE_REQUIRED_MESSAGE);
      return false;
    }
    return true;
  };

  // Un solo objeto para todos los errores de campo
  const [fieldErrors, setFieldErrors] = useState({});

  const handleRegister = async ({ fullName, username, email, password, confirmPassword }) => {
    // Mismas reglas que el backend: no se envía nada que vaya a rechazar
    const { isValid, errors } = validateForm({ fullName, username, email, password, confirmPassword }, REGISTER_RULES);
    setFieldErrors(errors);
    const hasInvite = checkInvite();
    if (!isValid || !hasInvite) return;

    try {
      await register(fullName, username, email, password, confirmPassword, cleanCode());
      navigate("/home");
    } catch (err) {
      if (isInviteError(err)) {
        setInviteError(err.code === "INVITE_REQUIRED" ? INVITE_REQUIRED_MESSAGE : INVITE_INVALID_MESSAGE);
      } else if (err.errors) {
        setFieldErrors({
          fullName: err.errors.fullName || "",
          username: err.errors.username || "",
          email: err.errors.email || "",
          password: err.errors.password || "",
          confirmPassword: err.errors.confirmPassword || ""
        });
      } else {
        // Error genérico
        const errorMsg = err.message || "Error al registrarse";
        if (err.status === 409 || errorMsg.includes("ya existe")) {
          setFieldErrors(errors => ({ ...errors, username: errorMsg }));
        } else {
          setFieldErrors(errors => ({ ...errors, email: errorMsg }));
        }
      }
    }
  };

  // The Google code is single use and the backend spends it when it looks for the invitation,
  // so the code is asked for before Google opens, not after.
  const handleGoogleSignup = async (code) => {
    setGoogleError("");
    try {
      await loginWithGoogle(code, cleanCode());
    } catch (err) {
      if (isInviteError(err)) setInviteError(err.code === "INVITE_REQUIRED" ? INVITE_REQUIRED_MESSAGE : INVITE_INVALID_MESSAGE);
      else setGoogleError(err.message);
    }
  };

  const handleLoginRedirect = async () => {
    navigate("/login");
  };

  return (
    <div className="register-container">
      <h2 className="register-title">Crear Cuenta</h2>
      <p className="register-subtitle">Únete a Asaltamontes Female 💖</p>

      {showInvite && (
        <div className="register-invite">
          <Input
            id="invite-code"
            label="Código de invitación"
            value={inviteCode}
            onChange={(e) => { setInviteCode(e.target.value); setInviteError(""); }}
            placeholder="Tu código"
            error={inviteError}
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            maxLength={64}
          />
          {!inviteError && <p className="register-invite__hint">También lo necesitas para registrarte con Google.</p>}
        </div>
      )}

      <RegisterForm
        onSubmit={handleRegister}
        fullNameErrorMessage={fieldErrors.fullName}
        usernameErrorMessage={fieldErrors.username}
        emailErrorMessage={fieldErrors.email}
        passwordErrorMessage={fieldErrors.password}
        confirmPasswordErrorMessage={fieldErrors.confirmPassword}
      />

      <div className="login-divider">
        <span>o</span>
      </div>

      <div className="google-login-wrapper">
        <GoogleLoginButton onLoginSuccess={handleGoogleSignup} onBeforeLogin={checkInvite} />
      </div>
      {googleError && <p className="register-google-error" role="alert">{googleError}</p>}
      <p className="register-login">
        ¿Ya tienes cuenta?{" "}
        <span
          style={{ cursor: "pointer", color: "var(--primary)" }}
          onClick={handleLoginRedirect}
        >
          Iniciar sesión
        </span>
      </p>
    </div>
  );
};

export default Register;
