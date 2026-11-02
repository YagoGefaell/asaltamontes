import "./SettingsMenu.css";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useIsStaff } from "../../features/admin/hooks/useIsStaff";
import FormError from "../../shared/forms/FormError";
import InstallAppSheet from "../../features/pwa/InstallAppSheet";
import { useInstallApp } from "../../features/pwa/useInstallApp";

export default function SettingsMenu() {
  const navigate = useNavigate();
  const { logout } = useAuth();
  const [error, setError] = useState("");
  const isStaff = useIsStaff();
  const { standalone } = useInstallApp();
  const [installOpen, setInstallOpen] = useState(false);

  const handleLogout = async () => {
    setError("");
    try {
      await logout();
      navigate("/access");
    } catch (err) {
      console.error("Error al cerrar sesión:", err);
      setError("No se ha podido cerrar la sesión. Inténtalo de nuevo.");
    }
  };

  const sections = [
    {
      title: "Cuenta",
      items: [
        { label: "Perfil", path: "/settings/profile" },
        { label: "Notificaciones", path: "/settings/notifications" },
        { label: "Ajustes de privacidad", path: "/settings/privacy" },
        { label: "Seguridad", path: "/settings/security" },
        { label: "Verificar email", path: "/settings/verify-email" },
      ],
    },
    ...(isStaff === "staff"
      ? [{ title: "Moderación", items: [{ label: "Denuncias", path: "/admin" }] }]
      : []),
  ];

  return (
    <div className="settings-menu">
      {sections.map((section) => (
        <div key={section.title} className="settings-section">
          <h3 className="section-title">{section.title}</h3>
          <ul className="section-list">
            {section.items.map((item) => (
              <li
                key={item.label}
                className="settings-item"
                onClick={() => navigate(item.path)}
              >
                <span>{item.label}</span>
                <span className="arrow">›</span>
              </li>
            ))}
          </ul>
        </div>
      ))}
      {!standalone && (
        <div className="settings-section">
          <ul className="section-list">
            <li
              className="settings-item"
              role="button"
              tabIndex={0}
              onClick={() => setInstallOpen(true)}
              onKeyDown={(e) => (e.key === "Enter" || e.key === " ") && setInstallOpen(true)}
            >
              <span>Instalar app</span>
              <span className="arrow">›</span>
            </li>
          </ul>
        </div>
      )}
      <button type="button" className="logout-button" onClick={handleLogout}>
        Cerrar sesión
      </button>
      <FormError message={error} />
      <InstallAppSheet open={installOpen} onClose={() => setInstallOpen(false)} />
    </div>
  );
}
