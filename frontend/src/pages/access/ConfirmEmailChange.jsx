import { useEffect, useRef, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import i18n from "../../i18n/index.js";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { confirmEmailChangeRequest } from "../../features/auth/services/auth.service.js";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import "./VerifyEmail.css";

const invalidLink = () => i18n.t("confirmEmailChange.invalidLink");

/** Destination of the link sent to the NEW address (T24b2): public, consumes the one-time token by POST. */
export default function ConfirmEmailChange() {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const token = params.get("token");
  const navigate = useNavigate();
  const { isAuthenticated } = useAuth();
  const [status, setStatus] = useState(token ? "confirming" : "failed");
  const [error, setError] = useState(token ? "" : invalidLink);
  // The token is single-use: StrictMode's second effect run must not spend it twice
  const started = useRef(false);

  useEffect(() => {
    if (!token || started.current) return;
    started.current = true;
    confirmEmailChangeRequest(token)
      .then(() => setStatus("done"))
      .catch((requestError) => {
        setError(requestError.status === 429
          ? i18n.t("emailLink.tooManyAttempts")
          : requestError.status === 400
            ? invalidLink()
            : i18n.t("confirmEmailChange.error"));
        setStatus("failed");
      });
  }, [token]);

  const leave = () => navigate(isAuthenticated ? "/home" : "/login", { replace: true });

  return (
    <div className="verify-email">
      <h1 className="verify-email__title">
        {status === "done" ? t("confirmEmailChange.doneTitle") : t("settings.titles.changeEmail")}
      </h1>
      {status === "confirming" && <p className="verify-email__text">{t("emailLink.checking")}</p>}
      {status === "done" && (
        <>
          <p className="verify-email__text">{t("confirmEmailChange.doneText")}</p>
          <Button onClick={leave}>{isAuthenticated ? t("emailLink.continue") : t("common.login")}</Button>
        </>
      )}
      {status === "failed" && (
        <>
          <FormError message={error} />
          <Button variant="secondary" onClick={leave}>{isAuthenticated ? t("emailLink.goHome") : t("common.login")}</Button>
        </>
      )}
    </div>
  );
}
