import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { useRegistrationMode } from "../../features/auth/hooks/useRegistrationMode.js";
import { isGoogleSignupExpired, isInviteError, isTermsError } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button.jsx";
import FormError from "../../shared/forms/FormError.jsx";
import Input from "../../shared/forms/Input.jsx";
import TermsCheckbox from "../../features/legal/TermsCheckbox.jsx";
import LegalLinks from "../../features/legal/LegalLinks.jsx";
import CookieNotice from "../../features/legal/CookieNotice.jsx";
import { TERMS_VERSION } from "../../features/legal/legalDocuments.js";
import { validators } from "../../utils/validation.js";
import "./Register.css";

// Same messages as the normal registration form
const INVITE_INVALID_MESSAGE = "Código no válido o caducado";
const INVITE_REQUIRED_MESSAGE = "Escribe tu código de invitación para crear la cuenta.";
const TERMS_MESSAGE = "Para crear la cuenta tienes que aceptar los términos y la política de privacidad.";
const ACCOUNT_EXISTS_MESSAGE = "Ya existe una cuenta con este email. Vuelve a pulsar «Continuar con Google» para entrar.";

/**
 * First time with Google (BUG-112): the registration form, without the Google button and without passwords, filled in
 * with what Google gave us. The account does not exist until she sends it with the invitation code (INVITE_ONLY) and
 * the terms accepted. `pending` is { signupToken, email, fullName, suggestedUsername }.
 */
export default function RegisterFromGoogle({ pending, initialInviteCode = "" }) {
  const navigate = useNavigate();
  const { completeGoogleSignup } = useAuth();
  const mode = useRegistrationMode();

  const [fullName, setFullName] = useState(pending.fullName ?? "");
  const [username, setUsername] = useState(pending.suggestedUsername ?? "");
  const [inviteCode, setInviteCode] = useState(initialInviteCode);
  const [termsAccepted, setTermsAccepted] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [inviteError, setInviteError] = useState("");
  const [termsError, setTermsError] = useState("");
  const [formError, setFormError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const showInvite = mode === "INVITE_ONLY" || inviteCode !== "";
  const cleanCode = () => inviteCode.replace(/\s+/g, "");

  const backToRegister = (state) => navigate("/register", { replace: true, state });

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) return;
    setFormError("");

    const name = fullName.trim();
    const user = username.trim().toLowerCase();
    const errors = {};
    const nameError = validators.fullName(name);
    const userError = validators.username(user);
    if (nameError) errors.fullName = nameError;
    if (userError) errors.username = userError;
    setFieldErrors(errors);

    const missingInvite = mode === "INVITE_ONLY" && !cleanCode();
    if (missingInvite) setInviteError(INVITE_REQUIRED_MESSAGE);
    if (!termsAccepted) setTermsError(TERMS_MESSAGE);
    if (nameError || userError || missingInvite || !termsAccepted) return;

    setSubmitting(true);
    try {
      await completeGoogleSignup({
        signupToken: pending.signupToken,
        fullName: name,
        username: user,
        inviteCode: cleanCode(),
        acceptedTermsVersion: TERMS_VERSION,
      });
      navigate("/home");
    } catch (err) {
      if (isGoogleSignupExpired(err)) {
        // The token lasts a few minutes: she has to go through Google again
        backToRegister({ googleExpired: true });
        return;
      }
      if (isInviteError(err)) {
        setInviteError(INVITE_INVALID_MESSAGE);
      } else if (isTermsError(err)) {
        setTermsError(err.message || TERMS_MESSAGE);
      } else if (err.errors) {
        setFieldErrors({ fullName: err.errors.fullName || "", username: err.errors.username || "" });
      } else if (err.status === 409) {
        setFormError(ACCOUNT_EXISTS_MESSAGE);
      } else {
        setFormError(err.message || "Error al crear la cuenta");
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="register-container has-legal-footer">
      <h2 className="register-title">Termina tu registro</h2>
      <p className="register-subtitle">Hemos rellenado tus datos con tu cuenta de Google. Revísalos y completa lo que falta.</p>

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

      <form className="form" onSubmit={handleSubmit} noValidate>
        <Input
          label="Nombre Completo"
          type="text"
          value={fullName}
          onChange={(e) => { setFullName(e.target.value); setFieldErrors((prev) => ({ ...prev, fullName: "" })); }}
          placeholder="Nombre Completo"
          error={fieldErrors.fullName}
          required
        />

        <Input
          label="Nombre de usuaria"
          type="text"
          value={username}
          onChange={(e) => { setUsername(e.target.value); setFieldErrors((prev) => ({ ...prev, username: "" })); }}
          placeholder="Usuario"
          error={fieldErrors.username}
          autoCapitalize="none"
          autoCorrect="off"
          spellCheck={false}
          required
        />

        <div>
          <Input
            label="Email"
            type="email"
            value={pending.email}
            onChange={() => {}}
            className="register-readonly"
            readOnly
          />
          <p className="register-invite__hint">Verificado por Google.</p>
        </div>

        <TermsCheckbox
          checked={termsAccepted}
          onChange={(value) => { setTermsAccepted(value); setTermsError(""); }}
          error={termsError}
        />

        <FormError message={formError} />

        <Button type="submit" variant="primary" disabled={submitting}>
          Crear Cuenta
        </Button>
      </form>

      <p className="register-login">
        <button type="button" className="register-link-button" onClick={() => backToRegister(undefined)}>
          Prefiero registrarme con otro email
        </button>
      </p>
      <CookieNotice />
      <LegalLinks />
    </div>
  );
}
