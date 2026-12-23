import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import { forgotPasswordRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import Input from "../../shared/forms/Input";
import { validators } from "../../utils/validation.js";
import i18n from "../../i18n/index.js";
import "./VerifyEmail.css";

function requestError(error) {
  if (error.status === 429) {
    return error.retryAfter > 60
      ? i18n.t("common.tooManyLinks", { minutes: Math.ceil(error.retryAfter / 60) })
      : i18n.t("common.waitForLink");
  }
  return i18n.t("common.linkError");
}

/** «¿Olvidaste tu contraseña?» (T24b2). The answer is the same whether or not the address has an account. */
export default function ForgotPassword() {
  const { t } = useTranslation();
  const [email, setEmail] = useState("");
  const [fieldError, setFieldError] = useState("");
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();
    const address = email.trim().toLowerCase();
    const invalid = validators.email(address);
    setFieldError(invalid || "");
    setError("");
    if (invalid) return;
    setSending(true);
    try {
      await forgotPasswordRequest(address);
      setSent(true);
    } catch (requestFailure) {
      setError(requestError(requestFailure));
    } finally {
      setSending(false);
    }
  };

  if (sent) {
    return (
      <div className="verify-email">
        <h1 className="verify-email__title">{t("forgotPassword.sentTitle")}</h1>
        <p className="verify-email__text">{t("forgotPassword.sentText")}</p>
        <Link to="/login" className="verify-email__link">{t("common.backToLogin")}</Link>
      </div>
    );
  }

  return (
    <div className="verify-email">
      <h1 className="verify-email__title">{t("forgotPassword.title")}</h1>
      <p className="verify-email__text">{t("forgotPassword.text")}</p>
      <form className="form" onSubmit={handleSubmit} noValidate>
        <Input
          label={t("common.email")}
          id="forgot-email"
          type="email"
          autoComplete="email"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          placeholder={t("common.emailPlaceholder")}
          error={fieldError}
          required
        />
        <FormError message={error} />
        <Button type="submit" loading={sending}>{t("common.sendLink")}</Button>
      </form>
      <Link to="/login" className="verify-email__link">{t("common.backToLogin")}</Link>
    </div>
  );
}
