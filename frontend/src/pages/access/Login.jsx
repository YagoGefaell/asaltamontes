import { useState } from "react";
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
      <h2 className="login-title">Iniciar sesión</h2>
      <p className="login-subtitle">Bienvenida de nuevo 💖</p>

      <LoginForm onSubmit={handleLogin} errorMessage={errorMessage} />

      <p className="login-forgot">
        <Link to="/forgot-password">¿Olvidaste tu contraseña?</Link>
      </p>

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

      <p className="login-register">
        ¿No tienes cuenta?{" "}
        <Link to="/register" state={keepReturnTo(state)}>Crear cuenta</Link>
      </p>
      <CookieNotice />
      <LegalLinks />
    </div>
  );
};

export default Login;
