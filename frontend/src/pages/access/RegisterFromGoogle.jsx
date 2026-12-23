import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import i18n from "../../i18n/index.js";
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
import { keepReturnTo, returnTo } from "../../features/auth/returnTo.js";
import { validators } from "../../utils/validation.js";
import "./Register.css";

// Same messages as the normal registration form
const termsMessage = () => i18n.t("register.termsRequired");

/**
 * First time with Google (BUG-112): the registration form, without the Google button and without passwords, filled in
 * with what Google gave us. The account does not exist until she sends it with the invitation code (INVITE_ONLY) and
 * the terms accepted. `pending` is { signupToken, email, fullName, suggestedUsername }.
 */
export default function RegisterFromGoogle({ pending, initialInviteCode = "", routerState }) {
  const { t } = useTranslation();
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

  // The invitation (typed or from the link, T98) goes back with her: router state only, never the URL
  const backToRegister = (state) => navigate("/register", {
    replace: true,
    state: { ...state, ...(cleanCode() && { inviteCode: cleanCode() }), ...keepReturnTo(routerState) },
  });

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
    if (missingInvite) setInviteError(t("register.inviteRequired"));
    if (!termsAccepted) setTermsError(termsMessage());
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
      navigate(returnTo(routerState));
    } catch (err) {
      if (isGoogleSignupExpired(err)) {
        // The token lasts a few minutes: she has to go through Google again
        backToRegister({ googleExpired: true });
        return;
      }
      if (isInviteError(err)) {
        setInviteError(t("register.inviteInvalid"));
      } else if (isTermsError(err)) {
        setTermsError(err.message || termsMessage());
      } else if (err.errors) {
        setFieldErrors({ fullName: err.errors.fullName || "", username: err.errors.username || "" });
      } else if (err.status === 409) {
        setFormError(t("googleSignup.accountExists"));
      } else {
        setFormError(err.message || t("googleSignup.error"));
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="register-container has-legal-footer">
      <h2 className="register-title">{t("googleSignup.title")}</h2>
      <p className="register-subtitle">{t("googleSignup.subtitle")}</p>

      {showInvite && (
        <div className="register-invite">
          <Input
            id="invite-code"
            label={t("register.inviteLabel")}
            value={inviteCode}
            onChange={(e) => { setInviteCode(e.target.value); setInviteError(""); }}
            placeholder={t("register.invitePlaceholder")}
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
          label={t("register.fullName")}
          type="text"
          value={fullName}
          onChange={(e) => { setFullName(e.target.value); setFieldErrors((prev) => ({ ...prev, fullName: "" })); }}
          error={fieldErrors.fullName}
          required
        />

        <Input
          label={t("common.username")}
          type="text"
          value={username}
          onChange={(e) => { setUsername(e.target.value); setFieldErrors((prev) => ({ ...prev, username: "" })); }}
          placeholder={t("common.usernamePlaceholder")}
          error={fieldErrors.username}
          autoCapitalize="none"
          autoCorrect="off"
          spellCheck={false}
          required
        />

        <TermsCheckbox
          checked={termsAccepted}
          onChange={(value) => { setTermsAccepted(value); setTermsError(""); }}
          error={termsError}
        />

        <FormError message={formError} />

        <Button type="submit" variant="primary" disabled={submitting}>
          {t("common.createAccount")}
        </Button>
      </form>

      <p className="register-login">
        <button type="button" className="register-link-button" onClick={() => backToRegister(undefined)}>
          {t("googleSignup.otherEmail")}
        </button>
      </p>
      <CookieNotice />
      <LegalLinks />
    </div>
  );
}
