import { useLocation, useNavigate, useSearchParams } from "react-router-dom";
import RegisterForm from "../../features/auth/components/RegisterForm.jsx";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import Input from "../../shared/forms/Input.jsx";
import { useEffect, useRef, useState } from "react";
import { useRegistrationMode } from "../../features/auth/hooks/useRegistrationMode.js";
import { isInviteError, isTermsError } from "../../features/auth/services/auth.service.js";
import { REGISTER_RULES, validateForm } from "../../utils/validation.js";
import TermsCheckbox from "../../features/legal/TermsCheckbox.jsx";
import LegalLinks from "../../features/legal/LegalLinks.jsx";
import CookieNotice from "../../features/legal/CookieNotice.jsx";
import { TERMS_VERSION } from "../../features/legal/legalDocuments.js";
import "./Register.css";

// One neutral message for every cause (missing, expired, used up, revoked): it must not reveal which
const INVITE_INVALID_MESSAGE = "Código no válido o caducado";
const INVITE_REQUIRED_MESSAGE = "Escribe tu código de invitación para crear la cuenta.";
const TERMS_MESSAGE = "Para crear la cuenta tienes que aceptar los términos y la política de privacidad.";

const Register = () => {
  const navigate = useNavigate();
  // Access/Login send her here when Google found no account (BUG-112)
  const fromGoogle = useLocation().state?.fromGoogle === true;
  const { register, loginWithGoogle } = useAuth();

  const mode = useRegistrationMode();
  const [searchParams, setSearchParams] = useSearchParams();
  // Invitation link (?invite=CODE): fills the field and leaves the code out of the address bar
  const [inviteCode, setInviteCode] = useState(() => searchParams.get("invite") ?? "");
  const [inviteError, setInviteError] = useState("");
  const [googleError, setGoogleError] = useState("");
  // Unticked on purpose: it is her explicit acceptance, for the form and for Google
  const [termsAccepted, setTermsAccepted] = useState(false);
  const [termsError, setTermsError] = useState("");
  const showInvite = mode === "INVITE_ONLY" || inviteCode !== "";
  const inviteFocused = useRef(false);

  useEffect(() => {
    if (!searchParams.has("invite")) return;
    const next = new URLSearchParams(searchParams);
    next.delete("invite");
    setSearchParams(next, { replace: true });
  }, [searchParams, setSearchParams]);

  // Point her at the first thing to fill in: the code when it is needed, else the terms
  useEffect(() => {
    if (!fromGoogle || inviteFocused.current || !mode) return;
    const target = mode === "INVITE_ONLY" ? document.getElementById("invite-code") : null;
    if (target) {
      inviteFocused.current = true;
      target.focus();
    }
  }, [fromGoogle, mode, showInvite]);

  const cleanCode = () => inviteCode.replace(/\s+/g, "");

  // Returns false (and says why) when the mode needs a code and there is none
  const checkInvite = () => {
    if (mode === "INVITE_ONLY" && !cleanCode()) {
      setInviteError(INVITE_REQUIRED_MESSAGE);
      return false;
    }
    return true;
  };

  // Returns false (and says why) while the terms are not ticked
  const checkTerms = () => {
    if (!termsAccepted) {
      setTermsError(TERMS_MESSAGE);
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
    const hasTerms = checkTerms();
    if (!isValid || !hasInvite || !hasTerms) return;

    try {
      await register(fullName, username, email, password, confirmPassword, cleanCode(), TERMS_VERSION);
      navigate("/home");
    } catch (err) {
      if (isInviteError(err)) {
        setInviteError(err.code === "INVITE_REQUIRED" ? INVITE_REQUIRED_MESSAGE : INVITE_INVALID_MESSAGE);
      } else if (isTermsError(err)) {
        setTermsError(err.message || TERMS_MESSAGE);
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
      await loginWithGoogle(code, cleanCode(), TERMS_VERSION);
    } catch (err) {
      if (isInviteError(err)) setInviteError(err.code === "INVITE_REQUIRED" ? INVITE_REQUIRED_MESSAGE : INVITE_INVALID_MESSAGE);
      else if (isTermsError(err)) setTermsError(err.message || TERMS_MESSAGE);
      else setGoogleError(err.message);
    }
  };

  // Both ways of creating an account need the invitation and the terms before anything is sent
  const checkBeforeGoogle = () => {
    const hasInvite = checkInvite();
    const hasTerms = checkTerms();
    return hasInvite && hasTerms;
  };

  const handleLoginRedirect = async () => {
    navigate("/login");
  };

  return (
    <div className="register-container has-legal-footer">
      <h2 className="register-title">Crear Cuenta</h2>
      <p className="register-subtitle">Únete a Asaltamontes Female 💖</p>

      {fromGoogle && mode && (
        <p className="register-google-notice" role="status">
          {mode === "OPEN"
            ? "Aún no tienes cuenta. Para crearla con Google, acepta los términos y vuelve a pulsar «Continuar con Google»."
            : "Aún no tienes cuenta. Para crearla con Google, escribe tu código de invitación, acepta los términos y vuelve a pulsar «Continuar con Google»."}
        </p>
      )}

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
        beforeSubmit={
          <TermsCheckbox
            checked={termsAccepted}
            onChange={(value) => { setTermsAccepted(value); setTermsError(""); }}
            error={termsError}
          />
        }
      />

      <div className="login-divider">
        <span>o</span>
      </div>

      <div className="google-login-wrapper">
        <GoogleLoginButton onLoginSuccess={handleGoogleSignup} onBeforeLogin={checkBeforeGoogle} />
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
      <CookieNotice />
      <LegalLinks />
    </div>
  );
};

export default Register;
