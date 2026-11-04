import "./SettingsMenu.css";
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../../features/auth/hooks/useAuth";
import { useIsAdmin } from "../../features/admin/hooks/useIsAdmin";
import { useIsStaff } from "../../features/admin/hooks/useIsStaff";
import { LEGAL_DOCUMENTS, LEGAL_ORDER } from "../../features/legal/legalDocuments";
import FormError from "../../shared/forms/FormError";
import FeedbackSheet from "../../features/feedback/components/FeedbackSheet";
import InstallAppSheet from "../../features/pwa/InstallAppSheet";
import { useInstallApp } from "../../features/pwa/useInstallApp";

export default function SettingsMenu() {
  const navigate = useNavigate();
  const { logout } = useAuth();
  const [error, setError] = useState("");
  const isStaff = useIsStaff();
  const { standalone } = useInstallApp();
  const [installOpen, setInstallOpen] = useState(false);
  const [feedbackOpen, setFeedbackOpen] = useState(false);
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
        ...(standalone ? [] : [{ label: "Instalar app", onSelect: () => setInstallOpen(true) }]),
        { label: "Enviar feedback", onSelect: () => setFeedbackOpen(true) },
      ],
    },
    ...(isStaff === "staff"
      ? [{ title: "Moderación", items: [
          { label: "Denuncias", path: "/admin" },
          { label: "Feedback", path: "/admin?tab=feedback" },
          ...(isAdmin === "admin" ? [{ label: "Invitaciones", path: "/admin?tab=invites" }] : []),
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
      <InstallAppSheet open={installOpen} onClose={() => setInstallOpen(false)} />
      <FeedbackSheet open={feedbackOpen} onClose={() => setFeedbackOpen(false)} />
    </div>
  );
}
