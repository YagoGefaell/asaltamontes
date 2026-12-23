import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { resetPasswordRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import Input from "../../shared/forms/Input";
import { validators } from "../../utils/validation.js";
import "./VerifyEmail.css";

/** Destination of the emailed reset link (T24b2): public, the token is the proof. */
export default function ResetPassword() {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const token = params.get("token");
  const navigate = useNavigate();
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState("");
  const [linkFailed, setLinkFailed] = useState(!token);
  const [sending, setSending] = useState(false);
  const [done, setDone] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError("");
    const errors = {
      password: validators.password(password) || "",
      confirmPassword: password !== confirmPassword ? t("validation.passwordMismatch") : "",
    };
    setFieldErrors(errors);
    if (errors.password || errors.confirmPassword) return;
    setSending(true);
    try {
      await resetPasswordRequest({ token, password, confirmPassword });
      setDone(true);
    } catch (requestError) {
      if (requestError.status === 400) {
        setLinkFailed(true);
      } else if (requestError.status === 409) {
        setFieldErrors({ confirmPassword: t("validation.passwordMismatch") });
      } else if (requestError.status === 429) {
        setError(t("resetPassword.tooManyAttempts"));
      } else {
        setError(t("resetPassword.error"));
      }
    } finally {
      setSending(false);
    }
  };

  if (done) {
    return (
      <div className="verify-email">
        <h1 className="verify-email__title">{t("resetPassword.doneTitle")}</h1>
        <p className="verify-email__text">{t("resetPassword.doneText")}</p>
        <Button onClick={() => navigate("/login", { replace: true })}>{t("common.login")}</Button>
      </div>
    );
  }

  if (linkFailed) {
    return (
      <div className="verify-email">
        <h1 className="verify-email__title">{t("resetPassword.invalidTitle")}</h1>
        <FormError message={t("resetPassword.invalidLink")} />
        <Button onClick={() => navigate("/forgot-password", { replace: true })}>{t("resetPassword.newLink")}</Button>
      </div>
    );
  }

  return (
    <div className="verify-email">
      <h1 className="verify-email__title">{t("resetPassword.title")}</h1>
      <form className="form" onSubmit={handleSubmit} noValidate>
        <Input
          label={t("resetPassword.newPassword")}
          id="reset-password"
          type="password"
          autoComplete="new-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          placeholder="••••••••••"
          error={fieldErrors.password}
          required
        />
        <Input
          label={t("resetPassword.repeatPassword")}
          id="reset-confirm-password"
          type="password"
          autoComplete="new-password"
          value={confirmPassword}
          onChange={(event) => setConfirmPassword(event.target.value)}
          placeholder="••••••••••"
          error={fieldErrors.confirmPassword}
          required
        />
        <FormError message={error} />
        <Button type="submit" loading={sending}>{t("resetPassword.submit")}</Button>
      </form>
      <Link to="/login" className="verify-email__link">{t("common.backToLogin")}</Link>
    </div>
  );
}
