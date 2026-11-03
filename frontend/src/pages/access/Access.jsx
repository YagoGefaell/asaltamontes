import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { isInviteError, isTermsError } from "../../features/auth/services/auth.service.js";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import logo from "../../assets/logo01.png";
import LegalLinks from "../../features/legal/LegalLinks.jsx";
import CookieNotice from "../../features/legal/CookieNotice.jsx";
import "./Access.css";

const Access = () => {
  const { loginWithGoogle } = useAuth();
  const navigate = useNavigate();
  const [googleError, setGoogleError] = useState("");

  // A new email cannot sign up with Google without an invitation (T25): send her to the form with the code field
  const handleGoogleError = (err) => {
    setGoogleError(isInviteError(err) || isTermsError(err)
      ? "No hay ninguna cuenta con ese email. Créala desde «Crear cuenta» (con tu código de invitación, si te hace falta)."
      : err.message);
  };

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
          Iniciar Sesión
        </button>
        <button
          className="btn-secondary"
          onClick={() => navigate("/register")}
        >
          Crear Cuenta
        </button>
      </div>
      <div className="login-divider">
        <span>o</span>
      </div>

      <div className="google-login-wrapper">
        <GoogleLoginButton onLoginSuccess={loginWithGoogle} onError={handleGoogleError} />
      </div>
      {googleError && <p className="access-google-error" role="alert">{googleError}</p>}
      <CookieNotice />
      <LegalLinks />
    </div>
  );
};

export default Access;
