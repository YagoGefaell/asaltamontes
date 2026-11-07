import "./SettingsMenu.css";
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useIsAdmin } from "../../features/admin/hooks/useIsAdmin";
import { useIsStaff } from "../../features/admin/hooks/useIsStaff";
import { LEGAL_DOCUMENTS, LEGAL_ORDER } from "../../features/legal/legalDocuments";
import FormError from "../../shared/forms/FormError";
import { useInstallApp } from "../../features/pwa/useInstallApp";
import { usePwaUpdate } from "../../hooks/usePwaUpdate";

export default function SettingsMenu() {
  const navigate = useNavigate();
  const { logout } = useAuth();
  const [error, setError] = useState("");
  const isStaff = useIsStaff();
  const { standalone } = useInstallApp();
  const { needRefresh } = usePwaUpdate();
  const isAdmin = useIsAdmin(isStaff === "staff");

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
    {
      title: "Legal",
      items: LEGAL_ORDER.map((slug) => ({ label: LEGAL_DOCUMENTS[slug].title, path: `/legal/${slug}` })),
    },
    {
      title: "Aplicación",
      items: [
        ...(standalone ? [] : [{ label: "Instalar app", path: "/settings/install" }]),
        { label: "Versión de la app", path: "/settings/version", detail: needRefresh ? "Actualización disponible" : "" },
        { label: "Enviar feedback", path: "/settings/feedback" },
      ],
    },
    ...(isStaff === "staff"
      ? [{ title: "Moderación", items: [
          { label: "Denuncias", path: "/admin/reports" },
          { label: "Feedback", path: "/admin/feedback" },
          ...(isAdmin === "admin"
            ? [{ label: "Verificaciones", path: "/admin/verifications" }, { label: "Invitaciones", path: "/admin/invites" }]
            : []),
        ] }]
      : []),
  ];

  return (
    <div className="settings-menu">
      {sections.map((section) => (
        <div key={section.title} className="settings-section">
          <h3 className="section-title">{section.title}</h3>
          <ul className="section-list">
            {section.items.map((item) => (
              <li key={item.label}>
                {item.onSelect ? (
                  <button type="button" className="settings-item" onClick={item.onSelect}>
                    <span>{item.label}</span>
                    <span className="arrow" aria-hidden="true">›</span>
                  </button>
                ) : (
                  <Link to={item.path} className="settings-item">
                    <span>{item.label}</span>
                    {item.detail && <span className="settings-item__detail">{item.detail}</span>}
                    <span className="arrow" aria-hidden="true">›</span>
                  </Link>
                )}
              </li>
            ))}
          </ul>
        </div>
      ))}
      <button type="button" className="logout-button" onClick={handleLogout}>
        Cerrar sesión
      </button>
      <FormError message={error} />
    </div>
  );
}
