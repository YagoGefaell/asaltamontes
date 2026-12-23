import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";
import { useGoogleEntry } from "../../features/auth/hooks/useGoogleEntry.js";
import { keepReturnTo } from "../../features/auth/returnTo.js";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import { isGoogleLoginEnabled } from '../../shared/components/googleLogin.js';
import logo from "../../assets/logo01.png";
import LegalLinks from "../../features/legal/LegalLinks.jsx";
import CookieNotice from "../../features/legal/CookieNotice.jsx";
import "./Access.css";

const Access = () => {
  const { t } = useTranslation();
  const enterWithGoogle = useGoogleEntry();
  const navigate = useNavigate();
  // The address she opened without a session goes on to the login or the sign-up (BUG-140)
  const state = keepReturnTo(useLocation().state);
  const [googleError, setGoogleError] = useState("");

  // A new email goes to /register, pre-filled from Google (BUG-112)
  const handleGoogleError = (err) => setGoogleError(err.message);

  return (
    <div className="access-container has-legal-footer">
      <header className="access-header">
        <h1 className="access-title">Asaltamontes Female</h1>
        <p className="access-subtitle">{t("access.subtitle")}</p>
      </header>

      <div className="access-illustration">
        <img
          src={logo}
          alt="Women community"
        />
      </div>

      <div className="access-buttons">
        <button
          className="btn-primary"
          onClick={() => navigate("/login", { state })}
        >
          {t("common.login")}
        </button>
        <button
          className="btn-secondary"
          onClick={() => navigate("/register", { state })}
        >
          {t("common.createAccount")}
        </button>
      </div>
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
      {googleError && <p className="access-google-error" role="alert">{googleError}</p>}
      <CookieNotice />
      <LegalLinks />
    </div>
  );
};

export default Access;
