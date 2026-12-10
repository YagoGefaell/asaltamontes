import { useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { keepReturnTo, returnTo } from "../../features/auth/returnTo.js";
import RegisterForm from "../../features/auth/components/RegisterForm.jsx";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { useGoogleEntry } from "../../features/auth/hooks/useGoogleEntry.js";
import RegisterFromGoogle from "./RegisterFromGoogle.jsx";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import Input from "../../shared/forms/Input.jsx";
import { useEffect, useState } from "react";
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

// First time with Google (BUG-112): Access, Login and the button below send her here with the pending sign-up in
// the router state, and she gets the same form without the Google button. Without that state (direct visit, or
// a link) it is the normal registration.
const Register = () => {
  const state = useLocation().state;
  if (state?.googleSignup?.signupToken) {
    return <RegisterFromGoogle pending={state.googleSignup} initialInviteCode={state.inviteCode ?? ""} routerState={state} />;
  }
  return <PasswordRegister googleExpired={state?.googleExpired === true} routerState={state} />;
};

const PasswordRegister = ({ googleExpired, routerState }) => {
  const navigate = useNavigate();
  const { register } = useAuth();
  const enterWithGoogle = useGoogleEntry();

  const mode = useRegistrationMode();
  const [searchParams, setSearchParams] = useSearchParams();
  // Invitation link (?invite=CODE): fills the field and leaves the code out of the address bar. Coming back
  // from the Google form (expired token, another email) the code travels in the router state (T98).
  const [inviteCode, setInviteCode] = useState(() => {
    const fromState = routerState?.inviteCode;
    return searchParams.get("invite") ?? (typeof fromState === "string" ? fromState : "");
  });
  const [inviteError, setInviteError] = useState("");
  const [googleError, setGoogleError] = useState("");
  // Unticked on purpose: it is her explicit acceptance
  const [termsAccepted, setTermsAccepted] = useState(false);
  const [termsError, setTermsError] = useState("");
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
      navigate(returnTo(routerState));
    } catch (err) {
      if (isInviteError(err)) {
        setInviteError(INVITE_INVALID_MESSAGE);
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

  // Google never creates the account from here: a new email comes back to this page as a pre-filled
  // form (RegisterFromGoogle), where the invitation and the terms are asked for (BUG-112).
  const handleGoogleSignup = async (code) => {
    setGoogleError("");
    try {
      await enterWithGoogle(code, { inviteCode: cleanCode() });
    } catch (err) {
      setGoogleError(err.message);
    }
  };

  const handleLoginRedirect = async () => {
    navigate("/login", { state: keepReturnTo(routerState) });
  };

  return (
    <div className="register-container has-legal-footer">
      <h2 className="register-title">Crear Cuenta</h2>
      <p className="register-subtitle">Únete a Asaltamontes Female 💖</p>

      {googleExpired && (
        <p className="register-google-notice" role="status">
          La sesión con Google ha caducado. Vuelve a pulsar «Continuar con Google» para seguir.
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
        <GoogleLoginButton onLoginSuccess={handleGoogleSignup} />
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
