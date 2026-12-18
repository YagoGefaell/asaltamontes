import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useGoogleEntry } from "../../features/auth/hooks/useGoogleEntry.js";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import { isGoogleLoginEnabled } from '../../shared/components/googleLogin.js';
import logo from "../../assets/logo01.png";
import LegalLinks from "../../features/legal/LegalLinks.jsx";
import CookieNotice from "../../features/legal/CookieNotice.jsx";
import "./Access.css";

const Access = () => {
  const enterWithGoogle = useGoogleEntry();
  const navigate = useNavigate();
  const [googleError, setGoogleError] = useState("");

  // A new email goes to /register, pre-filled from Google (BUG-112)
  const handleGoogleError = (err) => setGoogleError(err.message);

  return (
    <div className="access-container has-legal-footer">
      <header className="access-header">
        <h1 className="access-title">Asaltamontes Female</h1>
        <p className="access-subtitle">
          Conecta, comparte y crece con otras mujeres como tú.
        </p>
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
          onClick={() => navigate("/login")}
        >
          Iniciar sesión
        </button>
        <button
          className="btn-secondary"
          onClick={() => navigate("/register")}
        >
          Crear cuenta
        </button>
      </div>
      {isGoogleLoginEnabled() && (
        <>
          <div className="login-divider">
            <span>o</span>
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
