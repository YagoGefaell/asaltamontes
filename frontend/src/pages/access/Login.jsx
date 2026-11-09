import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { isInviteError, isTermsError } from "../../features/auth/services/auth.service.js";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import LoginForm from "../../features/auth/components/LoginForm.jsx";
import { TERMS_VERSION } from '../../features/legal/legalDocuments.js';
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
import LegalLinks from "../../features/legal/LegalLinks.jsx";
import CookieNotice from "../../features/legal/CookieNotice.jsx";
import "./Login.css";

function Login() {
  const { login, loginWithGoogle } = useAuth();
  const navigate = useNavigate();
  const [errorMessage, setErrorMessage] = useState("");

  const handleLogin = async ({ username, password }) => {
    try {
      await login(username, password);
      setErrorMessage("");
      navigate("/home");
    } catch (err) {
      setErrorMessage(err.message);
    }
  };

  // A new email cannot sign up with Google without the code/terms (T25): Register collects them first
  // The terms were accepted in the sheet before Google opened: they travel with the code
  const handleGoogle = (code) => loginWithGoogle(code, undefined, TERMS_VERSION);

  const handleGoogleError = (err) => {
    if (isInviteError(err) || isTermsError(err)) {
      navigate("/register", { state: { fromGoogle: true } });
      return;
    }
    setErrorMessage(err.message);
  };

  const handleRegisterRedirect = () => {
    navigate("/register");
  };

  return (
    <div className="login-container has-legal-footer">
      <h2 className="login-title">Iniciar Sesión</h2>
      <p className="login-subtitle">Bienvenida de nuevo 💖</p>

      <LoginForm onSubmit={handleLogin} errorMessage={errorMessage} />

      <p className="login-forgot">
        <Link to="/forgot-password">¿Olvidaste tu contraseña?</Link>
      </p>

      <div className="login-divider">
        <span>o</span>
      </div>

      <div className="google-login-wrapper">
        <GoogleLoginButton askTerms onLoginSuccess={handleGoogle} onError={handleGoogleError} />
      </div>

      <p className="login-register">
        ¿No tienes cuenta?{" "}
        <span
          style={{ cursor: "pointer", color: "var(--primary)" }}
          onClick={handleRegisterRedirect}
        >
          Crear cuenta
        </span>
      </p>
      <CookieNotice />
      <LegalLinks />
    </div>
  );
};

export default Login;
