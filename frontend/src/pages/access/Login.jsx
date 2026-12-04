import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth.js";
import { useGoogleEntry } from "../../features/auth/hooks/useGoogleEntry.js";
import { keepReturnTo, returnTo } from "../../features/auth/returnTo.js";
import LoginForm from "../../features/auth/components/LoginForm.jsx";
import { GoogleLoginButton } from '../../shared/components/GoogleLoginButton.jsx';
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

  const handleRegisterRedirect = () => {
    navigate("/register", { state: keepReturnTo(state) });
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
        <GoogleLoginButton onLoginSuccess={enterWithGoogle} onError={handleGoogleError} />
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
