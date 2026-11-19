import "./SettingsMenu.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import FormError from "../../shared/forms/FormError";
import { SettingsAction, SettingsGroup, SettingsLink } from "../../shared/ui/SettingsRows";
import { logoutEverywhereRequest } from "../../features/auth/services/auth.service";

export default function SecuritySettings() {
  const navigate = useNavigate();
  const { logout, currentUser } = useAuth();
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
      <SettingsGroup title="Acceso">
        <SettingsLink to="/settings/email" label="Cambiar email" />
        {currentUser?.hasPassword === false ? (
          <SettingsLink to="/settings/password/create" label="Crear contraseña" />
        ) : (
          <SettingsLink to="/settings/password" label="Cambiar contraseña" />
        )}
      </SettingsGroup>
      <SettingsAction
        label="Cerrar sesión en todos los dispositivos"
        description="Cierra tu sesión en el móvil, el ordenador y cualquier otro sitio donde la tengas abierta."
        onClick={handleLogoutEverywhere}
      />
      <FormError message={error} />
      <SettingsGroup title="Tus datos">
        <SettingsLink to="/settings/export" label="Descargar mis datos" />
        <SettingsLink to="/settings/delete-account" label="Eliminar cuenta" danger />
      </SettingsGroup>
    </div>
  );
}
