import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { useGoogleEntry } from "../../features/auth/hooks/useGoogleEntry.js";
import { keepReturnTo, returnTo } from "../../features/auth/returnTo.js";
import LoginForm from "../../features/auth/components/LoginForm.jsx";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import { isGoogleLoginEnabled } from '../../shared/components/googleLogin.js';
import LegalLinks from "../../features/legal/LegalLinks.jsx";
import CookieNotice from "../../features/legal/CookieNotice.jsx";
import "./Login.css";

function Login() {
  const { t } = useTranslation();
  const { login } = useAuth();
  const enterWithGoogle = useGoogleEntry();
  const navigate = useNavigate();
  const state = useLocation().state;
  const [errorMessage, setErrorMessage] = useState("");

  const handleLogin = async ({ username, password }) => {
    try {
      await login(username, password);
      setErrorMessage("");
      navigate(returnTo(state));
    } catch (err) {
      setErrorMessage(err.message);
    }
  };

  // A new email goes to /register, pre-filled from Google (BUG-112)
  const handleGoogleError = (err) => setErrorMessage(err.message);

  return (
    <div className="login-container has-legal-footer">
      <h2 className="login-title">{t("common.login")}</h2>
      <p className="login-subtitle">{t("login.subtitle")}</p>

      <LoginForm onSubmit={handleLogin} errorMessage={errorMessage} />

      <p className="login-forgot">
        <Link to="/forgot-password">{t("login.forgot")}</Link>
      </p>

      {isGoogleLoginEnabled() && (
        <>
          <div className="login-divider">
            <span>{t("common.or")}</span>
          </div>
          <div className="google-login-wrapper">
            <GoogleLoginButton onLoginSuccess={enterWithGoogle} onError={handleGoogleError} />
          </div>
        </>
      )}

      <p className="login-register">
        {t("login.noAccount")}{" "}
        <Link to="/register" state={keepReturnTo(state)}>{t("common.createAccount")}</Link>
      </p>
      <CookieNotice />
      <LegalLinks />
    </div>
  );
};

export default Login;
