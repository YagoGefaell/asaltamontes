import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import i18n from "../../../i18n/index.js";
import { useAuth } from "../hooks/useAuth.js";
import { resendVerificationEmailRequest } from "../services/auth.service.js";
import Button from "../../../shared/forms/Button";
import FormError from "../../../shared/forms/FormError";
import "./VerifyEmailPanel.css";

const COOLDOWN_SECONDS = 60;

function resendError(error) {
  if (error.status === 429) {
    return error.retryAfter > 60
      ? i18n.t("common.tooManyLinks", { minutes: Math.ceil(error.retryAfter / 60) })
      : i18n.t("common.waitForLink");
  }
  return i18n.t("common.linkError");
}

/**
 * Email verification status and «Reenviar» (T24a2), shared by the «Verifica tu email» screen and Ajustes.
 * Cooldown and errors stay inline.
 */
export default function VerifyEmailPanel() {
  const { t } = useTranslation();
  const { currentUser, setCurrentUser } = useAuth();
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const [error, setError] = useState("");

  useEffect(() => {
    if (cooldown <= 0) return undefined;
    const timer = setTimeout(() => setCooldown((seconds) => seconds - 1), 1000);
    return () => clearTimeout(timer);
  }, [cooldown]);

  if (!currentUser) return null;

  if (currentUser.isVerified !== false) {
    return (
      <p className="verify-panel__verified">{t("verifyEmail.verified", { email: currentUser.email })}</p>
    );
  }

  const resend = async () => {
    setSending(true);
    setError("");
    try {
      await resendVerificationEmailRequest();
      setSent(true);
      setCooldown(COOLDOWN_SECONDS);
    } catch (requestError) {
      if (requestError.status === 409) {
        setCurrentUser((previous) => (previous ? { ...previous, isVerified: true } : previous));
      } else {
        setError(resendError(requestError));
        if (requestError.status === 429) {
          setCooldown(Math.min(requestError.retryAfter ?? COOLDOWN_SECONDS, COOLDOWN_SECONDS));
        }
      }
    } finally {
      setSending(false);
    }
  };

  return (
    <div className="verify-panel">
      <p className="verify-panel__text">
        {sent
          ? t("verifyEmail.sent", { email: currentUser.email })
          : t("verifyEmail.pending", { email: currentUser.email })}
      </p>
      <FormError message={error} />
      <Button onClick={resend} loading={sending} disabled={cooldown > 0}>
        {cooldown > 0 ? t("verifyEmail.resendIn", { seconds: cooldown }) : t("verifyEmail.resend")}
      </Button>
    </div>
  );
}
