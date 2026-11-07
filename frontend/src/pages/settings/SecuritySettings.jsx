import "./SettingsMenu.css";
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import FormError from "../../shared/forms/FormError";
import { logoutEverywhereRequest } from "../../features/auth/services/auth.service";

export default function SecuritySettings() {
  const navigate = useNavigate();
  const { logout } = useAuth();
  const [error, setError] = useState("");

  // Reversible (she can log in again), so it runs at once without asking.
  const handleLogoutEverywhere = async () => {
    setError("");
    try {
      await logoutEverywhereRequest();
      await logout();
      navigate("/access");
    } catch (err) {
      console.error("Error al cerrar las sesiones:", err);
      setError(err.message);
    }
  };

  return (
    <div className="settings-menu">
      <ul className="section-list">
        <li>
          <Link to="/settings/email" className="settings-item">
            <span>Cambiar email</span>
            <span className="arrow" aria-hidden="true">›</span>
          </Link>
        </li>
        <li>
          <Link to="/settings/password" className="settings-item">
            <span>Cambiar contraseña</span>
            <span className="arrow" aria-hidden="true">›</span>
          </Link>
        </li>
        <li>
          <Link to="/settings/export" className="settings-item">
            <span>Descargar mis datos</span>
            <span className="arrow" aria-hidden="true">›</span>
          </Link>
        </li>
        <li>
          <button type="button" className="settings-item" onClick={handleLogoutEverywhere}>
            <span>Cerrar sesión en todos los dispositivos</span>
            <span className="arrow" aria-hidden="true">›</span>
          </button>
        </li>
      </ul>
      <FormError message={error} />
      <button type="button" className="logout-button" onClick={() => navigate("/settings/delete-account")}>
        Eliminar cuenta
      </button>
    </div>
  );
}
